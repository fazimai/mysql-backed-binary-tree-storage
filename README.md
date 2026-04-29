# 超大规模二叉树的外存化存储、读取与状态管理方案

## 1. 项目解决的问题

本项目是一个 `Java 17 + Maven + MySQL` 的命令行 Demo，重点不是单纯实现某个二叉树算法，而是验证一套面向超大规模二叉树的外存化方案。

要解决的问题：

1. 树节点数量很大时，不能把整棵树完整加载到 JVM 堆。
2. 深树使用递归 DFS 时，可能触发 Java 调用栈 `StackOverflowError`。
3. 仅用 JVM `Deque` 替代递归虽然能解决调用栈问题，但 `Deque` 和保存中间结果的 `Map` 仍会占用 JVM 堆。
4. 因此需要把树节点、遍历状态和 DP 中间结果都外存化到 MySQL。

本项目不是把 `Stack<Frame>` 原样序列化进数据库，而是把树结构、遍历状态和 DP 中间结果设计成数据库表，通过状态表推进计算。

## 2. 实现思路总览

### 2.1 树节点如何存到磁盘

本项目中的二叉树不是以 Java `TreeNode` 对象树的形式保存在 JVM 堆中，而是拆成一行行节点记录，写入 MySQL 的 `tree_node` 表。MySQL 默认使用 InnoDB 存储引擎，表数据最终落在 MySQL 的数据文件中，也就是磁盘上。

整体链路可以理解为：

```text
Java 命令行程序
    |
    | JDBC / HikariCP
    v
MySQL
    |
    | InnoDB 表和索引
    v
磁盘数据文件
```

逻辑上，一棵树会被拆成多行记录。比如：

```text
    -1
   /  \
  2   -1
```

在 `tree_node` 中可以表示为：

```text
tree_id | id | parent_id | left_child_id | right_child_id | value
--------|----|-----------|---------------|----------------|------
1       | 1  | null      | 2             | 3              | -1
1       | 2  | 1         | null          | null           | 2
1       | 3  | 1         | null          | null           | -1
```

在 Java 内存对象中，父子关系通常是：

```java
root.left = node2;
root.right = node3;
```

在数据库中，这个引用关系被改成了 id 关联：

```text
left_child_id = 2
right_child_id = 3
```

所以，本项目里的二叉树可以理解为：

```text
二叉树结构 = tree_node 表中的多行节点 + left_child_id/right_child_id/parent_id 关系
```

### 2.2 MySQL 内部大致用什么结构管理

`tree_node` 的主键是：

```text
(tree_id, id)
```

在 MySQL InnoDB 中，主键会形成聚簇索引，底层主要通过 B+Tree 组织。通俗理解是：MySQL 会按照 `tree_id` 和 `id` 给节点建立一棵便于查找的索引树。

当程序查询：

```sql
where tree_id = 1 and id = 100
```

MySQL 可以利用主键索引定位到这一行节点，而不是把整张表读到 Java 内存里再查找。

本项目还建立了：

```text
idx_tree_node_parent(tree_id, parent_id)
```

这个索引用于支持按父节点查找子节点、结构校验和后续扩展。

### 2.3 数据如何写入

项目支持两种写入方式：

```text
JSON 导入：适合样例树和测试数据
insert-node：适合模拟节点逐步落库
```

写入链路：

```text
JSON 文件 / insert-node 命令
    |
    v
ImportService / TreeNodeMutationService
    |
    v
TreeNodeRepository
    |
    v
tree_node 表
```

`insert-node` 插入并挂接父节点时，会在同一个事务里完成两件事：

```text
1. 插入新节点行
2. 更新父节点的 left_child_id 或 right_child_id
```

如果更新父节点失败，比如父节点对应 child slot 已经被占用，事务会回滚，避免出现半写入状态。

### 2.4 数据如何读取

计算时不会把整棵树加载到 Java 内存，而是每次按 `tree_id + node_id` 读取当前需要的单个节点。

读取链路：

```text
Calculator
    |
    | findById(treeId, nodeId)
    v
TreeNodeRepository
    |
    v
tree_node 主键索引
    |
    v
单个 TreeNodeRecord
```

这里的 `TreeNodeRecord` 只是数据库行模型，不包含 `left/right` 对象引用，因此不会在 Java 中形成完整对象树。

### 2.5 遍历状态如何外存化

如果只用非递归算法，通常会在 JVM 里维护：

```text
Deque<Frame>        作为显式遍历栈
Map<NodeId, Sum>    保存每个节点的 DP 结果
```

这能解决递归调用栈溢出，但在极端规模下，`Deque` 和 `Map` 本身也可能占用大量 JVM 堆。

本项目把这部分状态迁移到 MySQL：

```text
JVM Deque / Map
      |
      v
tree_calc_node_state
```

状态推进方式：

```text
ready 节点：processed=false and remaining_children=0
    |
    v
计算当前节点 down_sum
    |
    v
写入当前节点 down_sum，并标记 processed=true
    |
    v
把结果写回父节点 left_gain/right_gain
    |
    v
父节点 remaining_children -= 1
    |
    v
父节点依赖完成后成为新的 ready 节点
```

`tree_calc_task` 保存一次计算的整体状态，例如是否成功、是否存在合法路径、最大路径和、已处理节点数和错误信息。

### 2.6 最大路径和在项目中的角色

`calc-max-sum` 不是为了把项目做成单纯算法题，而是作为一个真实的树形 DP 场景，用来验证这套外存化方案是否可行：

1. 节点数据从 MySQL 按需读取；
2. 遍历状态保存在 MySQL；
3. DP 中间结果保存在 MySQL；
4. Java 不递归；
5. Java 不保存完整树；
6. Java 不保存全量 `downSum Map`。

因此，最大路径和是主验证场景，外存化存储、读取与状态管理才是项目主体。

## 3. 已实现功能

### 3.1 外存化存储

- 使用 `tree_node` 表保存二叉树节点。
- 通过 `tree_id + node_id` 唯一定位节点。
- 通过 `parent_id / left_child_id / right_child_id` 表达父子关系。
- 不依赖 Java 对象引用保存树结构。

### 3.2 按需读取

- 通过 `TreeNodeRepository.findById(treeId, nodeId)` 按需读取单个节点。
- 不使用 `select *` 全量加载整棵树。
- 不构造完整 Java `TreeNode left/right` 对象图。

### 3.3 数据写入

- 支持从 JSON 文件导入样例树。
- 支持 `insert-node` 单节点增量写入，用于模拟节点逐步落库。
- `insert-node` 只支持新增节点和可选父子挂接，不是完整 CRUD。

### 3.4 状态外存化

- 使用 `tree_calc_node_state` 保存遍历状态和 DP 中间结果。
- 使用 `tree_calc_task` 保存一次计算任务的整体结果。
- `calc-max-sum` 主流程不依赖 JVM 大 `Deque` 或 JVM 大 `Map` 保存全量状态。

### 3.5 验证业务场景

- `calc-max-sum`：DB-backed 状态表计算叶到叶最大 `value` 路径和，是验证外存化状态管理方案的主业务场景。
- `calc-depth`：非递归计算最大深度，辅助功能。
- `calc-longest-path`：非递归计算叶到叶最长路径，辅助功能。
- `demo`：初始化表、导入样例树并展示计算结果。

### 3.6 测试与规模验证

- 存储与读取测试。
- JSON 导入测试。
- `insert-node` 增量写入测试。
- DB-backed 最大路径和集成测试。
- 单节点、单链、负数、全负数等边界测试。
- 10000 深度单链树非递归测试。
- 8191 节点满二叉树规模测试。
- 可选 MySQL 规模测试。

## 4. 核心表设计

### 4.1 tree_node：存储树节点

`tree_node` 用于保存二叉树节点和节点关系。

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

说明：

- `tree_id`：树 id。
- `id`：节点 id。
- `parent_id`：父节点 id。
- `left_child_id/right_child_id`：左右孩子节点 id。
- `value`：节点权重。

`left_child_id / right_child_id` 相当于 Java 对象里的 `left / right` 引用，只不过这里存的是数据库中的节点 id。

### 4.2 tree_calc_node_state：存储遍历状态和 DP 中间结果

`tree_calc_node_state` 用于替代 JVM 中的大 `Deque` 和 `Map`。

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

说明：

- `remaining_children=0` 表示当前节点依赖的子节点都已经算完，可以被处理。
- `remaining_children=0` 不代表当前节点一定是叶子，是否叶子仍以 `tree_node.left_child_id/right_child_id` 为准。
- `left_gain/right_gain` 保存左右子树返回的结果。
- `down_sum` 保存当前节点向父节点返回的最大向下路径和。
- `processed` 表示当前节点是否已经计算完成。

### 4.3 tree_calc_task：存储任务级结果

`tree_calc_task` 用于保存一次计算的整体状态和结果。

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

## 5. 数据写入方式

### 5.1 JSON 导入

适合导入样例树和测试树。

```powershell
mvn exec:java "-Dexec.args=import --file=examples/sample-tree.json"
```

导入过程会做基础校验：

- 节点 id 不能重复；
- child id 必须存在；
- 节点不能指向自己；
- 左右孩子不能相同；
- child 的 `parentId` 应与父节点 child 字段一致。

### 5.2 单节点增量写入

适合模拟超大树节点逐步落库。

插入未挂接父节点的节点：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=1 --value=-1"
```

插入节点并挂到父节点左侧：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=4 --value=10 --parent-id=2 --side=left"
```

插入节点并挂到父节点右侧：

```powershell
mvn exec:java "-Dexec.args=insert-node --tree-id=1 --node-id=5 --value=20 --parent-id=2 --side=right"
```

边界：

- 只支持插入新节点；
- 不支持覆盖已有节点；
- 不支持修改已有节点 `value`；
- 不支持删除节点；
- 不支持移动节点或子树；
- 不修改历史 `tree_calc_task` 和 `tree_calc_node_state`；
- 插入后如果需要重新计算，请重新执行 `calc-max-sum`。

## 6. 数据读取方式

读取原则：

1. 所有计算通过 `tree_id + node_id` 读取单个节点。
2. 查询 SQL 明确列出字段，不使用 `select *`。
3. 不把整棵树加载成 Java 对象图。
4. `TreeNodeRecord` 只是数据库行模型，不是内存树节点。

典型读取接口：

```text
TreeNodeRepository.findById(Long treeId, Long nodeId)
```

HikariCP 用于复用数据库连接，避免高频单节点查询反复创建物理 MySQL 连接。连接池只解决连接复用问题，不改变单节点按需读取原则。

## 7. 状态外存化推进方式

`calc-max-sum` 的状态推进方式：

1. 根据 `tree_id / root_id` 创建一个 task。
2. 基于 `tree_node` 初始化 `tree_calc_node_state`。
3. 每个节点的 `remaining_children` 初始化为已有孩子数量。
4. 叶子节点 `remaining_children=0`，最先成为 ready 节点。
5. 每次从 MySQL 查询一批 ready 节点。
6. 计算当前节点的 `down_sum`。
7. 如果当前节点左右子树都存在，计算候选叶到叶路径和。
8. 把当前节点结果写回父节点的 `left_gain` 或 `right_gain`。
9. 父节点 `remaining_children -= 1`。
10. 父节点依赖全部完成后也会成为 ready。
11. 一直推进到 root 完成。

Java 内存中只保留当前批次 ready 节点和少量临时变量，不保存完整树、不保存完整遍历栈、不保存全量 `downSum Map`。

每个 ready 节点在一个事务中处理，当前节点 `processed` 标记、task 结果更新、父节点 gain 更新和 `remaining_children` 更新保持一致。

## 8. 最大路径和验证场景

`calc-max-sum` 用来验证这套外存化状态管理方案是否能完成真实树形 DP 计算。

路径定义：

- 叶到叶路径必须从一个叶子节点到另一个叶子节点；
- 路径和是路径上所有节点 `value` 之和；
- 单节点树、单链树没有合法叶到叶路径，返回 `hasPath=false`；
- 节点 `value` 可以为负数；
- 不能使用 `Math.max(0, childGain)` 丢弃负路径；
- 全负数树也要返回真实路径和。

运行命令：

```powershell
mvn exec:java "-Dexec.args=calc-max-sum --tree-id=1 --root-id=1"
```

输出示例：

```json
{
  "success" : true,
  "hasPath" : true,
  "maxLeafToLeafSum" : 0,
  "processedNodes" : 3,
  "recursive" : false,
  "loadWholeTree" : false
}
```

辅助命令：

```powershell
mvn exec:java "-Dexec.args=calc-depth --tree-id=1 --root-id=1"
mvn exec:java "-Dexec.args=calc-longest-path --tree-id=1 --root-id=1"
```

## 9. 运行方式

### 9.1 使用 Docker 启动 MySQL

如果本机没有 MySQL，可以使用项目自带的 `docker-compose.yml` 启动 MySQL 8.0。Docker Compose 只负责启动 MySQL，不包含 Java 应用本身。

启动 MySQL：

```powershell
docker compose up -d
```

检查容器：

```powershell
docker ps
```

检查端口：

```powershell
Test-NetConnection localhost -Port 3307
```

设置环境变量：

```powershell
$env:DB_URL="jdbc:mysql://localhost:3307/treecalc?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USER="root"
$env:DB_PASSWORD="123456"
```

Docker 默认将容器内 MySQL 的 `3306` 映射到宿主机 `3307`，避免和本机已有 MySQL `3306` 冲突。如果本机 `3307` 也被占用，可以修改 `docker-compose.yml`：

```yaml
ports:
  - "3308:3306"
```

同时把 `DB_URL` 改成：

```powershell
$env:DB_URL="jdbc:mysql://localhost:3308/treecalc?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
```

停止 Docker MySQL：

```powershell
docker compose down
```

删除 Docker 中的 MySQL 数据：

```powershell
docker compose down -v
```

### 9.2 使用本机 MySQL

创建数据库：

```sql
create database if not exists treecalc;
```

PowerShell 环境变量：

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/treecalc?useSSL=false&serverTimezone=UTC"
$env:DB_USER="root"
$env:DB_PASSWORD="你的 MySQL 密码"
```

如果遇到 MySQL 8 的 `Public Key Retrieval is not allowed`，可以把 `DB_URL` 改成：

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/treecalc?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
```

### 9.3 常用命令

初始化表结构：

```powershell
mvn exec:java "-Dexec.args=init-schema"
```

导入样例树：

```powershell
mvn exec:java "-Dexec.args=import --file=examples/sample-tree.json"
```

运行 demo：

```powershell
mvn exec:java "-Dexec.args=demo"
```

运行主验证场景：

```powershell
mvn exec:java "-Dexec.args=calc-max-sum --tree-id=1 --root-id=1"
```

确认 Docker MySQL 中的数据：

```powershell
docker exec -it treecalc-mysql mysql -uroot -p123456 -e "use treecalc; show tables;"
docker exec -it treecalc-mysql mysql -uroot -p123456 -e "use treecalc; select count(*) from tree_node;"
```

导入 `sample-tree.json` 后，`tree_node` 的 count 应为 `3`。

## 10. 测试说明

运行全部默认测试：

```powershell
mvn test
```

只运行存储、读取和增量写入相关测试：

```powershell
mvn "-Dtest=JdbcTreeNodeRepositoryTest,TreeNodeMutationServiceTest,TreeNodeMutationIntegrationTest" test
```

只运行 DB-backed 状态外存化主场景测试：

```powershell
mvn "-Dtest=MaxPathSumDbBackedCalculatorIntegrationTest,ImportAndCalculateIntegrationTest" test
```

只运行规模测试中的 JVM 内存算法验证：

```powershell
mvn "-Dtest=CalculatorScaleTest" test
```

默认情况下，可选 MySQL 规模测试会跳过。如果未配置 MySQL，MySQL 相关集成测试也会跳过，但不影响纯单元测试执行。

开启 MySQL 规模测试：

```powershell
$env:RUN_DB_SCALE_TESTS="true"
$env:SCALE_NODE_COUNT="5000"
mvn "-Dtest=MysqlScaleIntegrationTest" test
```

主要测试覆盖：

1. `tree_node` 存储和按需读取；
2. JSON 导入；
3. `insert-node` 增量写入；
4. DB-backed 最大路径和集成测试；
5. 单节点树；
6. 单链树；
7. 普通三节点树；
8. 包含负数的树；
9. 全负数树；
10. root 不存在；
11. child 不存在；
12. 自引用；
13. 左右孩子相同；
14. 10000 深度单链树；
15. 8191 节点满二叉树；
16. 可选 MySQL 规模测试。

更完整的测试说明见 `docs/main-test-cases.md`。

## 11. 当前边界

- 本项目是命令行 Demo，不是 Spring Boot / HTTP 服务；
- 不做完整分布式图计算；
- 不做任务恢复完整实现；
- 不做并发任务调度；
- 不做完整环检测；
- 不做完整多 root 检测；
- 不支持 update/delete/move 节点；
- 不承诺无限规模。

当前实现已经把树节点、计算状态和 DP 中间结果放到 MySQL；但更大规模下仍需要进一步优化批量 IO、状态清理、任务恢复和结构校验。

## 12. 后续扩展

1. 批量读取 `tree_node`，减少单节点查询次数；
2. 状态表清理命令；
3. 完整结构校验，包括环检测、多父节点、不可达节点；
4. 任务恢复；
5. 更大规模 MySQL 性能测试；
6. 可选 Spring Boot HTTP API。



