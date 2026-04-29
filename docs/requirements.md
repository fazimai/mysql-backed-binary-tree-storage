# 超大规模二叉树的外存化存储、读取与状态管理方案需求说明

## 1. 项目定位

本项目是一个 `Java + Maven + MySQL` 命令行 Demo，用于实现超大二叉树的外存存储、增量写入、按需读取和外存状态计算。

项目统一主线为：

```text
MySQL 存树节点 + MySQL 存遍历状态和 DP 中间结果 + 非递归外存状态推进 + 最大路径和验证场景
```

项目解决的问题包括：

1. 树节点数量很大时，不能把整棵树完整加载进 JVM 堆。
2. 深树使用递归 DFS 时，可能触发 Java 调用栈 `StackOverflowError`。
3. 仅用 JVM `Deque/Map` 替代递归时，遍历状态和 DP 中间结果仍可能占用大量 JVM 堆。
4. 因此需要把树节点、遍历状态和 DP 中间结果都外存化到 MySQL。

早期 `Deque/Map` 实现只作为内部参考和测试对照；最终主流程以 DB-backed 状态表实现为准。

## 2. 核心功能范围

### 2.1 树节点外存存储

1. 使用 MySQL `tree_node` 表保存所有二叉树节点。
2. 节点关系通过 `parent_id`、`left_child_id`、`right_child_id` 表达。
3. `left_child_id/right_child_id` 替代 Java 对象中的 `left/right` 引用。
4. 主键为 `(tree_id, id)`，支持通过 `tree_id + node_id` 定位单个节点。

### 2.2 按需读取

1. 计算和查询节点时通过 `treeId + nodeId` 按需读取单个节点。
2. 不允许 `select *` 全量读取整棵树到 Java。
3. 不允许构造完整 Java `TreeNode left/right` 对象图。
4. `TreeNodeRecord` 只是数据库行模型，不表示内存树对象。

### 2.3 数据接入

项目提供两种数据接入方式：

1. JSON 导入：用于导入样例树和测试树。
2. `insert-node` 单节点增量写入：用于支持树节点逐步落库。

`insert-node` 不是完整 CRUD 系统，只支持插入新节点和可选父子挂接。

### 2.4 状态外存化推进

1. `calc-max-sum` 是最终主计算命令。
2. 使用 `tree_calc_task` 保存任务级状态和结果。
3. 使用 `tree_calc_node_state` 保存每个节点的遍历状态和 DP 中间结果。
4. 主计算不能依赖 JVM `Deque` 保存完整遍历栈。
5. 主计算不能依赖 JVM `Map` 保存所有 `downSum`。
6. Java 内存只保存当前批次 ready 节点和少量临时变量。

### 2.5 辅助计算能力

项目保留两个辅助计算能力：

1. `calc-depth`：非递归计算最大深度。
2. `calc-longest-path`：非递归计算叶到叶最长路径，长度按节点数。

辅助能力用于展示基础树计算，不改变项目主线。

## 3. 增量写入需求

当前项目除了支持通过 JSON 导入样例树，也支持通过命令行按单个节点增量写入 `tree_node` 表。

命令示例：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=4 --value=10 --parent-id=2 --side=left"
```

含义：在 `tree_id=1` 的树中插入 `node_id=4`、`value=10` 的新节点，并将它挂接到 `parent_id=2` 的 `left` 位置。

也支持插入未挂接父节点的节点：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=1 --value=-1"
```

需求边界：

1. 只支持插入新节点。
2. 不支持覆盖已有节点。
3. 不支持修改已有节点 `value`。
4. 不支持删除节点。
5. 不支持移动节点或子树。
6. 不做完整环检测。
7. 不做完整多 root 检测。
8. 不修改历史 `tree_calc_task` 和 `tree_calc_node_state`。
9. 插入节点后如果需要重新计算，用户需要重新执行 `calc-max-sum`。

这样设计的原因：

1. 对超大树来说，数据可能是逐步产生的，不一定能一次性准备成完整 JSON。
2. 增量插入可以让节点直接落库，避免入口阶段依赖完整内存对象。
3. 为避免破坏树结构一致性，只支持新增节点和可选父子挂接，不支持复杂更新、删除和移动。

## 4. 最大路径和验证场景需求

`calc-max-sum` 计算叶子节点到叶子节点的最大 `value` 路径和。

要求：

1. 不能使用递归。
2. 不能全量加载整棵树。
3. 不能构造完整 Java `TreeNode` 对象图。
4. 不能使用 JVM 大 `Deque` 作为主遍历栈。
5. 不能使用 JVM `Map` 保存所有 `downSum`。
6. 必须通过 `tree_calc_node_state` 自底向上推进状态。
7. `remaining_children=0` 只表示依赖子节点均已完成，不表示当前节点一定是叶子。
8. 是否叶子必须以 `tree_node.left_child_id/right_child_id` 为准。
9. 父节点 gain 更新必须防重复消费，只有成功写入空的 `left_gain/right_gain` 后才能减少 `remaining_children`。
10. 当前节点标记 `processed=true` 时必须带 `processed=false` 条件，避免重复处理。
11. 如果 `markProcessed` 影响行数为 0，返回 `TREE_STATE_STUCK`。
12. 如果更新父节点 `left_gain/right_gain` 时影响行数为 0，返回 `TREE_STATE_STUCK`。

## 5. 路径定义与结果语义

叶到叶路径定义：

1. 路径必须从一个叶子节点到另一个叶子节点。
2. 路径和为路径上所有节点 `value` 之和。
3. 单节点树、单链树没有合法叶到叶路径。
4. 节点 `value` 允许为负数。
5. 不能使用 `Math.max(0, childGain)` 丢弃负路径。
6. 全负数树如果存在合法叶到叶路径，应返回真实负数路径和。

最大路径和结果：

```text
hasPath=true/false
maxLeafToLeafSum=Long 或 null
processedNodes=已处理节点数
recursive=false
loadWholeTree=false
```

说明：

- `hasPath=false` 表示合法输入下不存在两个叶子节点，不是系统失败。
- `maxLeafToLeafSum` 初始值为 `null`，候选值可以是负数；当当前最大值为 `null` 或候选值更大时更新。
- 如果状态推进过程中没有 ready 节点但 root 未完成，返回 `TREE_STATE_STUCK`，表示可能存在环或非法结构。
- 每个 ready 节点一个事务，事务内完成当前节点 state 读取、`down_sum` 计算、`processed` 标记、task 结果更新、父节点 gain 和 `remaining_children` 更新。

## 6. 数据假设

1. 当前实现假设同一 `tree_id` 下的节点属于以 `root_id` 为根的一棵树。
2. 当前不处理不可达节点。
3. 当前不做完整不可达节点检测。
4. 当前不做完整环检测。
5. 当前不做完整多 root 检测。
6. 完整结构校验属于后续扩展。

## 7. 测试要求

测试应覆盖：

1. `tree_node` 存储和通过 `tree_id + node_id` 按需读取。
2. JSON 导入。
3. `insert-node` 增量写入和父子挂接。
4. DB-backed 最大路径和主流程。
5. 单节点树和单链树无合法路径。
6. 负数节点和全负数树。
7. root 不存在、child 不存在、自引用、左右孩子相同。
8. 深树不触发 `StackOverflowError`。
9. 中等规模树可以完成计算。
10. 可选 MySQL 规模测试。

## 8. 非目标范围

当前方案不是完整分布式图处理平台，不实现：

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

对更大规模数据，后续仍需要批量 IO、索引优化、任务恢复、状态清理和更完整的结构校验。


