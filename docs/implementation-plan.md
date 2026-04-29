# 超大规模二叉树的外存化存储、读取与状态管理方案实现说明

## 1. 当前实现目标

当前项目已经实现一个 `Java 17 + Maven + MySQL + JDBC + HikariCP` 的命令行 Demo，核心目标是：

1. 用 MySQL 存储二叉树节点。
2. 支持 JSON 导入和单节点增量写入。
3. 通过 `tree_id + node_id` 按需读取节点。
4. 不全量加载整棵树。
5. 不构造完整 Java `TreeNode` 对象图。
6. 不使用递归。
7. 用 MySQL 状态表保存遍历状态和 DP 中间结果。
8. 通过 DB-backed 自底向上 DP 计算叶到叶最大 `value` 路径和。

`calc-max-sum` 是最终主命令；旧的 `Deque/Map` 版本只作为内部参考和测试对照。

## 2. 实现模块顺序

项目实现按以下模块组织：

1. 存储层：`tree_node` 表、节点写入、节点按需读取。
2. 数据接入层：JSON 导入、`insert-node` 单节点增量写入。
3. 状态表层：`tree_calc_task`、`tree_calc_node_state`。
4. 主计算层：`MaxPathSumDbBackedCalculator`。
5. 辅助计算层：`MaxDepthCalculator`、`LongestPathCalculator`。
6. CLI 层：命令解析和 JSON 输出。
7. 测试层：单元测试、集成测试、规模测试。

## 3. SQL

`sql/schema.sql` 包含三张表。

### 3.1 tree_node

用途：存储二叉树节点和父子关系。

关键字段：

```text
tree_id
id
parent_id
left_child_id
right_child_id
value
created_at
updated_at
```

约束：

- 主键：`(tree_id, id)`。
- 索引：`idx_tree_node_parent (tree_id, parent_id)`。
- 计算时不全量加载该表。

### 3.2 tree_calc_task

用途：保存一次最大路径和计算的任务状态和最终结果。

关键字段：

```text
task_id
tree_id
root_id
status
has_path
max_leaf_to_leaf_sum
processed_nodes
error_code
error_message
created_at
updated_at
```

### 3.3 tree_calc_node_state

用途：保存节点级遍历状态和 DP 中间结果。

关键字段：

```text
task_id
tree_id
node_id
parent_id
left_gain
right_gain
down_sum
remaining_children
processed
updated_at
```

索引：

```text
idx_ready_nodes(task_id, processed, remaining_children)
idx_parent(task_id, tree_id, parent_id)
```

## 4. model

核心模型：

- `TreeNodeRecord`：`tree_node` 行模型。
- `CalcTaskRecord`：`tree_calc_task` 行模型。
- `CalcNodeStateRecord`：`tree_calc_node_state` 行模型。
- `InsertNodeResult`：`insert-node` 输出结果。
- `MaxPathSumResult`：最大路径和输出结果。
- `DepthResult`：最大深度输出结果。
- `LongestPathResult`：叶到叶最长路径输出结果。

说明：

- `TreeNodeRecord` 不是内存树对象，只是数据库行模型。
- 项目不创建包含 `left/right` 引用的完整 `TreeNode` 对象图。

## 5. repository

### 5.1 TreeNodeRepository

职责：访问 `tree_node`。

核心方法：

```text
findById(treeId, nodeId)
exists(treeId, nodeId)
insertNode(conn, node)
attachLeftChildIfEmpty(conn, treeId, parentId, childId)
attachRightChildIfEmpty(conn, treeId, parentId, childId)
deleteByTreeId(conn, treeId)
insert(conn, record)
```

要求：

1. 查询节点通过 `tree_id + node_id`。
2. 不使用 `select *` 全量加载整棵树。
3. 更新父节点 child slot 时必须带 `left_child_id is null` 或 `right_child_id is null` 条件。
4. 如果父节点 child slot 更新影响行数为 0，视为 `CHILD_SLOT_OCCUPIED` 或状态冲突。

### 5.2 CalcTaskRepository

职责：访问 `tree_calc_task`。

核心方法：

```text
insertTask(conn, task)
findById(taskId)
updateMaxResultIfGreater(conn, taskId, candidate)
incrementProcessedNodes(conn, taskId)
markSuccess(conn, taskId, hasPath, maxSum, processedNodes)
markFailed(conn, taskId, errorCode, message)
findCurrentMaxSum(conn, taskId)
```

要求：

- `max_leaf_to_leaf_sum` 初始为 `null`。
- `candidate` 可以为负数。
- 当前最大值为 `null` 或 `candidate` 更大时才更新。

### 5.3 CalcNodeStateRepository

职责：访问 `tree_calc_node_state`。

核心方法：

```text
initializeNodeStates(conn, taskId, treeId)
findReadyNodes(taskId, limit)
findState(conn, taskId, treeId, nodeId)
markProcessed(conn, taskId, treeId, nodeId, downSum)
updateParentGainAndDecreaseRemaining(conn, taskId, treeId, parentId, leftChild, gain)
isProcessed(taskId, treeId, nodeId)
cleanupTaskState(taskId)
```

要求：

1. 初始化状态使用 `insert into ... select ... from tree_node where tree_id = ?`，不把所有节点加载到 Java 再插入。
2. ready 节点条件为 `processed=false and remaining_children=0`。
3. `markProcessed` 必须带 `processed=false` 条件。
4. 更新父节点 gain 时必须要求目标 gain 字段为 `null`。
5. 只有成功写入 gain 时，父节点 `remaining_children` 才能减 1。

## 6. service

### 6.1 ImportService

职责：从 JSON 导入树节点。

流程：

1. 读取 JSON 文件。
2. 校验 `treeId`。
3. 校验节点 id 重复。
4. 校验左右孩子不能相同。
5. 校验节点不能指向自己。
6. 校验 child id 是否存在于 JSON。
7. 校验 child 的 `parentId` 与父节点 child 字段一致。
8. 开启事务。
9. 删除当前 `treeId` 旧节点。
10. 插入新节点。
11. commit；失败 rollback。

### 6.2 TreeNodeMutationService

职责：实现 `insert-node` 单节点增量写入。

核心方法：

```text
InsertNodeResult insertNode(Long treeId, Long nodeId, Long value, Long parentId, String side)
```

流程：

1. 校验 `treeId/nodeId/value`。
2. 校验 `nodeId` 不存在。
3. 校验 `nodeId != parentId`。
4. 如果有 `parentId`，校验父节点存在。
5. 如果有 `parentId`，校验 `side` 为 `left/right`。
6. 如果没有 `parentId`，不允许传 `side`。
7. 开启事务。
8. 插入新节点。
9. 必要时更新父节点 `left_child_id/right_child_id`。
10. commit；失败 rollback。

边界：

- 只支持新增节点。
- 不支持覆盖、删除、移动节点。
- 不修改历史计算任务和状态表。
- 插入后如果需要重新计算，用户需要重新执行 `calc-max-sum`。

### 6.3 SchemaService

职责：执行 `sql/schema.sql` 初始化表结构。

### 6.4 DemoService

职责：运行演示流程。

流程：

1. 初始化表结构。
2. 导入 `examples/sample-tree.json`。
3. 执行最大深度、叶到叶最长路径、DB-backed 最大路径和计算。
4. 输出固定结构 JSON。

## 7. calculator

### 7.1 MaxPathSumDbBackedCalculator：状态外存化验证场景

最终主实现。

要求：

1. `treeId == null` 抛 `INVALID_ARGUMENT`。
2. `rootId == null` 返回 `hasPath=false`。
3. root 不存在抛 `ROOT_NOT_FOUND`。
4. 创建 task。
5. 初始化 node_state。
6. 循环查询 ready 节点。
7. 每个 ready 节点一个事务。
8. 计算 `down_sum`。
9. 更新 task 最大路径和。
10. 标记当前节点 processed。
11. 回写父节点 gain。
12. root processed 后返回结果。
13. ready 为空但 root 未完成时抛 `TREE_STATE_STUCK`。

禁止：

- 不使用递归。
- 不使用 JVM `Deque<Frame>` 作为主遍历栈。
- 不使用 JVM `Map<Long, Long>` 保存所有 `downSum`。
- 不使用 `Math.max(0, childGain)`。
- 不构造完整树对象图。

### 7.2 MaxDepthCalculator

辅助实现。

- 使用显式栈或队列。
- 不使用递归。
- 深度按节点数计算。
- 通过 repository 按节点读取。

### 7.3 LongestPathCalculator

辅助实现。

- 使用非递归后序遍历。
- 长度按节点数计算。
- 只有左右子树都存在时更新叶到叶候选路径。
- 单节点树、单链树返回 `hasPath=false`。

## 8. cli

支持命令：

```text
init-schema
import --file=examples/sample-tree.json
insert-node --tree-id=1 --node-id=4 --value=10 --parent-id=2 --side=left
demo
calc-max-sum --tree-id=1 --root-id=1
calc-depth --tree-id=1 --root-id=1
calc-longest-path --tree-id=1 --root-id=1
```

说明：

- `calc-max-sum` 是 DB-backed 状态表主实现。
- `calc-depth` 和 `calc-longest-path` 是辅助能力。
- CLI 输出统一为 JSON。

## 9. tests

测试优先级：

1. 存储与读取测试。
2. JSON 导入测试。
3. `insert-node` 增量写入测试。
4. 状态外存化最大路径和验证场景测试。
5. 算法边界测试。
6. 规模测试。
7. 命令行解析测试。

主要覆盖：

- 节点可持久化到 MySQL；
- 节点可通过 `tree_id + node_id` 按需读取；
- `insert-node` 可以插入孤立节点、左孩子、右孩子；
- 重复节点、父节点不存在、child slot 占用会失败；
- JSON 导入后可以计算；
- 单节点树、单链树返回 `hasPath=false`；
- 全负数树返回真实负数路径和；
- 深树不会触发 `StackOverflowError`；
- MySQL 规模测试默认跳过，设置 `RUN_DB_SCALE_TESTS=true` 后运行。

## 10. 当前边界

当前不实现：

1. Spring Boot HTTP API。
2. 网页。
3. Redis。
4. 分布式计算。
5. 并发任务调度。
6. 任务恢复完整实现。
7. 完整环检测。
8. 完整多 root 检测。
9. update/delete/move 节点功能。
10. 无限规模保证。

## 11. 后续扩展建议

1. 批量读取 `tree_node`，减少单节点查询次数。
2. 状态表清理命令。
3. 完整结构校验，包括环检测、多父节点、不可达节点。
4. 任务恢复。
5. 更大规模 MySQL 性能测试。
6. 可选 Spring Boot HTTP API。


