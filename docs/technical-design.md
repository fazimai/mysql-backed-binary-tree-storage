# 超大规模二叉树的外存化存储、读取与状态管理方案技术方案

## 1. 技术栈

```text
Java 17
Maven
MySQL
JDBC
HikariCP
Jackson
JUnit 5
命令行 Demo
```

不使用 Spring Boot：当前目标是命令行 Demo，不需要 HTTP API、Web 容器或复杂应用生命周期。

## 2. 总体方案

项目主线按数据流组织：

```text
节点写入 MySQL -> 按 tree_id + node_id 读取节点 -> 状态表推进 -> 最大路径和场景验证
```

核心表：

1. `tree_node`：存储二叉树节点和父子关系。
2. `tree_calc_node_state`：存储遍历状态和 DP 中间结果。
3. `tree_calc_task`：存储一次计算任务的结果和错误信息。

核心约束：

1. 不递归。
2. 不 `select *` 全量加载整棵树。
3. 不构造完整 Java `TreeNode` 对象图。
4. `calc-max-sum` 不使用 JVM 大 `Deque` 作为主遍历栈。
5. `calc-max-sum` 不使用 JVM 大 `Map` 保存所有 `downSum`。
6. Java 内存只保存当前批次 ready 节点和少量临时变量。

早期 `Deque/Map` 实现仅作为内部参考实现和单元测试对照，不作为主流程。

## 3. 树节点存储设计

### 3.1 tree_node 表

```sql
create table if not exists tree_node (
    tree_id bigint not null,
    id bigint not null,
    parent_id bigint null,
    left_child_id bigint null,
    right_child_id bigint null,
    value bigint not null,
    created_at datetime not null,
    updated_at datetime not null,
    primary key (tree_id, id),
    index idx_tree_node_parent (tree_id, parent_id)
);
```

字段说明：

- `tree_id`：树 id，用于区分不同树。
- `id`：节点 id。
- `parent_id`：父节点 id，root 或孤立节点可为空。
- `left_child_id/right_child_id`：父到子的关系，替代 Java 对象引用。
- `value`：节点权重。
- `created_at/updated_at`：写入和更新时间。

设计要求：

1. 计算和查询节点时通过 `(tree_id, id)` 精确定位单个节点。
2. 不全量扫描并加载整棵树到 Java。
3. 不构造 `TreeNode.left/right` 对象图。
4. `idx_tree_node_parent` 用于父子结构查询和后续扩展。

## 4. 数据接入设计

### 4.1 JSON 导入

JSON 导入用于样例树和测试数据。导入流程：

1. 读取 JSON 文件。
2. 校验节点 id 是否重复。
3. 校验 child id 是否存在。
4. 校验节点不能指向自己。
5. 校验左右孩子不能相同。
6. 校验 child 的 `parentId` 与父节点 child 字段一致。
7. 使用事务删除当前 `treeId` 旧节点并插入新节点。
8. 失败回滚。

JSON 导入适合样例和测试，不要求用于超大数据的一次性完整导入。

### 4.2 单节点增量插入

`insert-node` 用于支持节点逐步落库。

命令：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=4 --value=10 --parent-id=2 --side=left"
```

也支持插入未挂接父节点的节点：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=1 --value=-1"
```

参数说明：

1. `tree-id`：必填。
2. `node-id`：必填。
3. `value`：必填。
4. `parent-id`：可选。
5. `side`：可选。
6. 如果 `parent-id` 存在，则 `side` 必须为 `left` 或 `right`。
7. 如果 `parent-id` 不存在，则 `side` 不能传。

写入规则：

1. 新节点写入 `tree_node`。
2. 新节点 `parent_id` 设置为 `parent-id`。
3. 新节点 `left_child_id/right_child_id` 默认为 `null`。
4. 如果指定 `parent-id` 和 `side`，同时更新父节点对应 child 字段。
5. 插入新节点和更新父节点必须在同一个事务中完成。
6. 任意一步失败必须回滚。

校验规则：

1. `treeId`、`nodeId`、`value` 不能为空。
2. `nodeId` 不能已存在。
3. `nodeId` 不能等于 `parentId`。
4. 如果 `parentId` 不为空，父节点必须存在。
5. 如果 `parentId` 不为空，`side` 必须是 `left` 或 `right`。
6. 如果 `parentId` 为空，`side` 不能传。
7. 如果 `side=left`，父节点 `left_child_id` 必须为空。
8. 如果 `side=right`，父节点 `right_child_id` 必须为空。

父节点 child slot 是否为空，最终通过带条件的 update 保证：

```sql
update tree_node
set left_child_id = ?, updated_at = ?
where tree_id = ?
  and id = ?
  and left_child_id is null;
```

右孩子同理。如果 update 影响行数为 0，返回 `CHILD_SLOT_OCCUPIED`。

错误码：

```text
NODE_ALREADY_EXISTS
PARENT_NOT_FOUND
INVALID_CHILD_SIDE
CHILD_SLOT_OCCUPIED
```

与计算状态表的关系：

1. `insert-node` 只修改 `tree_node`。
2. 不修改历史 `tree_calc_task`。
3. 不修改历史 `tree_calc_node_state`。
4. 插入节点后，如果需要基于新树重新计算，用户需要重新执行 `calc-max-sum`。
5. `calc-max-sum` 每次创建新的 task 和新的 node_state。

## 5. 状态表设计

### 5.1 tree_calc_task

```sql
create table if not exists tree_calc_task (
    task_id varchar(64) primary key,
    tree_id bigint not null,
    root_id bigint null,
    status varchar(32) not null,
    has_path boolean null,
    max_leaf_to_leaf_sum bigint null,
    processed_nodes bigint not null,
    error_code varchar(64) null,
    error_message varchar(512) null,
    created_at datetime not null,
    updated_at datetime not null
);
```

说明：

- `status`：任务状态，例如 `RUNNING`、`SUCCESS`、`FAILED`。
- `has_path`：是否存在合法叶到叶路径。
- `max_leaf_to_leaf_sum`：最大路径和，允许为负数，初始为 `null`。
- `processed_nodes`：已处理节点数。
- `error_code/error_message`：失败时记录错误信息。

### 5.2 tree_calc_node_state

```sql
create table if not exists tree_calc_node_state (
    task_id varchar(64) not null,
    tree_id bigint not null,
    node_id bigint not null,
    parent_id bigint null,
    left_gain bigint null,
    right_gain bigint null,
    down_sum bigint null,
    remaining_children int not null,
    processed boolean not null,
    updated_at datetime not null,
    primary key (task_id, tree_id, node_id),
    index idx_ready_nodes (task_id, processed, remaining_children),
    index idx_parent (task_id, tree_id, parent_id)
);
```

字段说明：

- `left_gain/right_gain`：左右子树已计算出的向下最大路径和。
- `down_sum`：当前节点到某个叶子的最大路径和。
- `remaining_children`：依赖子节点中尚未完成的数量。
- `processed`：当前节点是否已完成 DP。

重要语义：

- `remaining_children=0` 只表示依赖子节点均已完成。
- `remaining_children=0` 不表示当前节点一定是叶子。
- 是否叶子必须以 `tree_node.left_child_id/right_child_id` 为准。

## 6. 状态外存化推进流程

`calc-max-sum` 是 DB-backed 状态表主实现。

主流程：

1. 校验 `treeId` 和 `rootId`。
2. 创建 `task_id`。
3. 插入 `tree_calc_task`，初始 `status=RUNNING`。
4. 基于 `tree_node` 初始化 `tree_calc_node_state`。
5. `remaining_children = 左孩子是否存在 + 右孩子是否存在`。
6. 循环查询 ready 节点：`processed=false and remaining_children=0`。
7. 每批读取少量 ready 节点，例如 `limit 100`。
8. 对每个 ready 节点开启一个事务。
9. 查询当前 `tree_node` 和当前 `node_state`。
10. 按左右孩子情况计算 `down_sum`。
11. 如果左右子树都存在，计算候选叶到叶路径和并更新 task 最大值。
12. 标记当前节点 `processed=true`。
13. 更新 `task.processed_nodes`。
14. 如果当前节点有父节点，把 `down_sum` 写回父节点 `left_gain/right_gain`。
15. 父节点 `remaining_children -= 1`。
16. root 处理完成后结束。
17. 如果 `max_leaf_to_leaf_sum` 为 `null`，返回 `hasPath=false`；否则返回 `hasPath=true`。

计算规则：

```text
叶子节点：down_sum = value
只有左子树：down_sum = value + left_gain
只有右子树：down_sum = value + right_gain
左右子树都存在：
  candidate = left_gain + value + right_gain
  max_leaf_to_leaf_sum = max(max_leaf_to_leaf_sum, candidate)，但初始值为 null
  down_sum = value + max(left_gain, right_gain)
```

负数要求：

1. `candidate` 可以是负数。
2. `max_leaf_to_leaf_sum` 初始为 `null`。
3. 不能以 `0` 作为默认最大值。
4. 不能使用 `Math.max(0, childGain)`。

状态一致性要求：

1. 当前节点 `processed` 更新必须带 `processed=false` 条件。
2. 如果 `markProcessed` 影响行数为 0，返回 `TREE_STATE_STUCK`。
3. 更新父节点 `left_gain/right_gain` 时必须要求目标 gain 字段为 `null`。
4. 只有成功写入 gain 时，父节点 `remaining_children` 才能减 1。
5. 如果父节点 gain 更新影响行数为 0，返回 `TREE_STATE_STUCK`。
6. 每个 ready 节点一个事务。
7. 事务内完成当前节点 state 读取、`down_sum` 计算、`processed` 标记、task 结果更新、父节点 gain 和 `remaining_children` 更新。
8. 事务失败时回滚当前 ready 节点处理。

异常结构防御：

- 如果没有 ready 节点但 root 未完成，返回 `TREE_STATE_STUCK`。
- `TREE_STATE_STUCK` 表示可能存在环、重复消费、非法结构或状态异常。

## 7. 命令设计

初始化表结构：

```powershell
mvn exec:java "-Dexec.args=init-schema"
```

JSON 导入：

```powershell
mvn exec:java "-Dexec.args=import --file=examples/sample-tree.json"
```

增量插入：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=4 --value=10 --parent-id=2 --side=left"
```

主验证场景：

```powershell
mvn exec:java "-Dexec.args=calc-max-sum --tree-id=1 --root-id=1"
```

辅助功能：

```powershell
mvn exec:java "-Dexec.args=calc-depth --tree-id=1 --root-id=1"
mvn exec:java "-Dexec.args=calc-longest-path --tree-id=1 --root-id=1"
```

演示命令：

```powershell
mvn exec:java "-Dexec.args=demo"
```

`demo` 可以展示最大深度、叶到叶最长路径、叶到叶最大路径和。其中最大路径和使用 DB-backed 主实现；最大深度和最长路径是辅助迭代实现。


## 8. 结果与异常

最大路径和成功输出：

```json
{
  "success": true,
  "hasPath": true,
  "maxLeafToLeafSum": 0,
  "processedNodes": 3,
  "recursive": false,
  "loadWholeTree": false
}
```

`insert-node` 成功输出：

```json
{
  "success": true,
  "treeId": 1,
  "nodeId": 4,
  "parentId": 2,
  "side": "left",
  "inserted": true
}
```

关键错误码：

```text
ROOT_NOT_FOUND
NODE_NOT_FOUND
INVALID_CHILD_ID
TREE_STATE_STUCK
NODE_ALREADY_EXISTS
PARENT_NOT_FOUND
INVALID_CHILD_SIDE
CHILD_SLOT_OCCUPIED
DB_ERROR
INVALID_ARGUMENT
```

## 9. 测试设计

测试分为：

1. 存储与读取测试：验证节点可落库，并通过 `tree_id + node_id` 按需读取。
2. 数据接入测试：验证 JSON 导入和 `insert-node` 增量写入。
3. 状态外存化主场景测试：验证状态表推进最大路径和验证场景。
4. 算法边界测试：覆盖单节点、单链、负数、全负数、root 不存在、child 不存在。
5. 规模测试：覆盖 10000 深度单链树、8191 节点满二叉树和可选 MySQL 规模测试。

## 10. 边界说明

当前目标不是完整分布式图处理平台：

- 不做 Spring Boot HTTP API；
- 不做网页；
- 不做 Redis；
- 不做分布式计算；
- 不做并发任务调度；
- 不做任务恢复完整实现；
- 不做完整环检测；
- 不做完整多 root 检测；
- 不做 update/delete/move 节点功能；
- 不承诺无限规模。

更大规模数据还需要批量 IO、索引优化、任务恢复、状态清理和完整结构校验。




