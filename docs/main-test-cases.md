# 测试用例说明文档

本文档用于说明项目的主要测试覆盖，顺序按“存储与读取 -> 状态外存化主场景 -> 算法边界 -> 规模验证”组织。前半部分先给出常用测试命令，再说明最核心的 4 类测试；后半部分按模块列出项目中的其他测试，方便展示完整覆盖情况。

## 1. 常用测试命令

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

开启 MySQL 规模测试：

```powershell
$env:RUN_DB_SCALE_TESTS="true"
$env:SCALE_NODE_COUNT="5000"
mvn "-Dtest=MysqlScaleIntegrationTest" test
```

说明：MySQL 规模测试默认跳过，只有设置 `RUN_DB_SCALE_TESTS=true` 时才运行。

## 2. 重点测试

### 2.1 存储与读取测试

重点证明：

1. `tree_node` 能存储二叉树节点。
2. 节点关系通过 `left_child_id / right_child_id / parent_id` 表达。
3. 可以通过 `tree_id + node_id` 按需读取单个节点。
4. `insert-node` 增量写入后可以重新读取节点。
5. 不需要构造完整 `TreeNode` 对象图。

说明：

```text
存储与读取测试验证了节点可以持久化到 MySQL，并通过 tree_id + node_id 按需读取，避免一次性把整棵树加载到 JVM 堆内存。
```

主要对应测试：

- `JdbcTreeNodeRepositoryTest.insertFindAndDeleteNode`
- `TreeNodeMutationServiceTest.insertOrphanNode`
- `TreeNodeMutationServiceTest.insertLeftChild`
- `TreeNodeMutationServiceTest.insertRightChild`
- `TreeNodeMutationIntegrationTest.insertNodesAndRecalculateMaxPathSum`

### 2.2 状态外存化主场景集成测试

重点证明：

1. `tree_calc_node_state` 能保存遍历状态。
2. 可以查询 ready 节点。
3. 可以自底向上推进 `down_sum`。
4. 可以回写父节点的 `left_gain / right_gain`。
5. 可以得到叶到叶最大路径和。

说明：

```text
状态外存化主场景集成测试验证了最大路径和验证场景不依赖递归栈和 JVM Map，而是通过 MySQL 状态表保存中间结果并自底向上推进。
```

主要对应测试：

- `ImportAndCalculateIntegrationTest.importSampleTreeAndCalculateMaxPathSum`
- `MaxPathSumDbBackedCalculatorIntegrationTest.threeNodeTreeReturnsZero`
- `MaxPathSumDbBackedCalculatorIntegrationTest.dbBackedResultMatchesDequeReference`
- `MaxPathSumDbBackedCalculatorIntegrationTest.duplicateParentGainUpdateReturnsFalse`
- `TreeNodeMutationIntegrationTest.insertNodesAndRecalculateMaxPathSum`

### 2.3 算法边界测试

重点证明：

1. 单节点树没有合法叶到叶路径，`hasPath=false`。
2. 单链树没有合法叶到叶路径，`hasPath=false`。
3. 负数路径不能被丢弃。
4. 全负数树返回真实负数路径和。
5. root 不存在时返回 `ROOT_NOT_FOUND`。

说明：

```text
算法边界测试验证了路径定义严格遵守叶到叶规则，并且支持负数节点，不使用 Math.max(0, childGain) 丢弃负路径。
```

主要对应测试：

- `MaxPathSumDbBackedCalculatorIntegrationTest.singleNodeHasNoPath`
- `MaxPathSumDbBackedCalculatorIntegrationTest.singleChainHasNoPath`
- `MaxPathSumDbBackedCalculatorIntegrationTest.allNegativeTreeReturnsRealNegativeSum`
- `MaxPathSumDbBackedCalculatorIntegrationTest.rootNotFoundThrowsRootNotFound`
- `MaxPathSumCalculatorTest.allNegativeTreeReturnsRealNegativeSum`

### 2.4 规模测试

重点证明：

1. 10000 深度单链树不会触发 `StackOverflowError`。
2. 8191 节点满二叉树计算正确。
3. 5000 / 10000 节点 MySQL 外存计算链路可跑通。

说明：

```text
规模测试用于证明核心算法不依赖 Java 递归调用栈，并验证 MySQL 外存链路在中等规模数据下可以完成计算。
```

主要对应测试：

- `CalculatorScaleTest.deepChainWithTenThousandNodesDoesNotUseRecursiveCallStack`
- `CalculatorScaleTest.fullBinaryTreeWith8191NodesCompletesAllCalculations`
- `MysqlScaleIntegrationTest.mysqlChainScaleCalculation`

## 3. 详细测试清单

### 3.1 存储、导入和读取

- `JsonUtilTest.readSampleTreeJson`
  - 验证 `examples/sample-tree.json` 可以正确解析。

- `ImportServiceValidationTest.duplicateNodeIdFails`
  - 验证 JSON 中节点 id 重复会失败。

- `ImportServiceValidationTest.childIdNotFoundFails`
  - 验证 child_id 不存在会失败。

- `ImportServiceValidationTest.selfReferenceFails`
  - 验证节点指向自己会失败。

- `ImportServiceValidationTest.sameLeftAndRightChildFails`
  - 验证左右孩子相同会失败。

- `ImportServiceValidationTest.parentChildMismatchFails`
  - 验证 child 的 parentId 与父节点 child 字段不一致会失败。

- `JdbcTreeNodeRepositoryTest.insertFindAndDeleteNode`
  - 验证 MySQL 中节点插入、按 `tree_id + node_id` 查询、按 `tree_id` 删除。

### 3.2 状态外存化最大路径和验证场景

- `ImportAndCalculateIntegrationTest.importSampleTreeAndCalculateMaxPathSum`
  - 验证导入样例树后可以执行 DB-backed 最大路径和计算。

- `MaxPathSumDbBackedCalculatorIntegrationTest.threeNodeTreeReturnsZero`
  - 验证普通三节点树的 DB-backed 最大路径和。

- `MaxPathSumDbBackedCalculatorIntegrationTest.singleNodeHasNoPath`
  - 验证单节点树无合法叶到叶路径。

- `MaxPathSumDbBackedCalculatorIntegrationTest.singleChainHasNoPath`
  - 验证单链树无合法叶到叶路径。

- `MaxPathSumDbBackedCalculatorIntegrationTest.allNegativeTreeReturnsRealNegativeSum`
  - 验证全负数树返回真实负数路径和。

- `MaxPathSumDbBackedCalculatorIntegrationTest.rootNotFoundThrowsRootNotFound`
  - 验证 root 不存在时返回 `ROOT_NOT_FOUND`。

- `MaxPathSumDbBackedCalculatorIntegrationTest.dbBackedResultMatchesDequeReference`
  - 验证 DB-backed 实现与 Deque/Map 参考实现结果一致。

- `MaxPathSumDbBackedCalculatorIntegrationTest.duplicateParentGainUpdateReturnsFalse`
  - 验证状态表重复消费防御。

### 3.3 insert-node 增量写入

- `TreeNodeMutationServiceTest.insertOrphanNode`
  - 验证插入 root/孤立节点成功。

- `TreeNodeMutationServiceTest.insertLeftChild`
  - 验证插入左孩子成功，并更新父节点 `left_child_id`。

- `TreeNodeMutationServiceTest.insertRightChild`
  - 验证插入右孩子成功，并更新父节点 `right_child_id`。

- `TreeNodeMutationServiceTest.failWhenNodeAlreadyExists`
  - 验证已有 nodeId 不能重复插入。

- `TreeNodeMutationServiceTest.failWhenParentNotFound`
  - 验证 parentId 不存在时失败。

- `TreeNodeMutationServiceTest.failWhenNodeEqualsParent`
  - 验证节点不能挂到自己下面。

- `TreeNodeMutationServiceTest.failWhenParentExistsButSideMissing`
  - 验证传了 parentId 但没传 side 时失败。

- `TreeNodeMutationServiceTest.failWhenSideInvalid`
  - 验证 side 不是 `left/right` 时失败。

- `TreeNodeMutationServiceTest.failWhenSideProvidedWithoutParent`
  - 验证未传 parentId 但传 side 时失败。

- `TreeNodeMutationServiceTest.failWhenLeftChildOccupied`
  - 验证父节点 left child 已占用时失败。

- `TreeNodeMutationServiceTest.failWhenRightChildOccupied`
  - 验证父节点 right child 已占用时失败。

- `TreeNodeMutationIntegrationTest.insertNodesAndRecalculateMaxPathSum`
  - 验证 insert-node 写入后可以重新执行 `calc-max-sum`。

### 3.4 辅助算法测试

- `MaxDepthCalculatorTest.threeNodeTreeDepthIsTwo`
  - 验证普通三节点树最大深度为 2。

- `MaxDepthCalculatorTest.singleNodeDepthIsOne`
  - 验证单节点树深度为 1。

- `MaxDepthCalculatorTest.chainDepthEqualsChainLength`
  - 验证单链树深度等于链长度。

- `MaxDepthCalculatorTest.nullRootMeansEmptyTree`
  - 验证 rootId 为空时深度为 0。

- `MaxDepthCalculatorTest.rootNotFoundThrowsRootNotFound`
  - 验证 root 不存在时失败。

- `MaxDepthCalculatorTest.childNotFoundThrowsInvalidChildId`
  - 验证 child 不存在时失败。

- `MaxDepthCalculatorTest.deepChainDoesNotUseRecursiveCallStack`
  - 验证深链不会触发递归栈溢出。

- `LongestPathCalculatorTest.threeNodeTreeLongestPathLengthIsThree`
  - 验证普通三节点树叶到叶最长路径长度为 3。

- `LongestPathCalculatorTest.singleNodeHasNoLeafToLeafPath`
  - 验证单节点树无合法叶到叶路径。

- `LongestPathCalculatorTest.singleChainHasNoLeafToLeafPath`
  - 验证单链树无合法叶到叶路径。

- `LongestPathCalculatorTest.complexTreeUsesNodeCountForLongestPath`
  - 验证最长路径按节点数计算。

- `LongestPathCalculatorTest.oneSideChildDoesNotUpdateLeafToLeafCandidate`
  - 验证只有一侧子树时不能形成叶到叶候选路径。

- `LongestPathCalculatorTest.rootNotFoundThrowsRootNotFound`
  - 验证 root 不存在时失败。

- `LongestPathCalculatorTest.childNotFoundThrowsInvalidChildId`
  - 验证 child 不存在时失败。

- `LongestPathCalculatorTest.deepChainDoesNotUseRecursiveCallStack`
  - 验证深链不会触发递归栈溢出。

### 3.5 参考实现和规模测试

- `MaxPathSumCalculatorTest.calculateThreeNodeTree`
  - 验证 Deque/Map 参考实现的普通三节点树。

- `MaxPathSumCalculatorTest.singleNodeHasNoLeafToLeafPath`
  - 验证参考实现中单节点树无合法路径。

- `MaxPathSumCalculatorTest.singleChainHasNoLeafToLeafPath`
  - 验证参考实现中单链树无合法路径。

- `MaxPathSumCalculatorTest.allNegativeTreeReturnsRealNegativeSum`
  - 验证参考实现中全负数树返回真实负数和。

- `MaxPathSumCalculatorTest.oneSideChildDoesNotUpdateLeafToLeafCandidate`
  - 验证参考实现中只有一侧子树不能更新叶到叶候选路径。

- `MaxPathSumCalculatorTest.rootNotFoundThrowsRootNotFound`
  - 验证参考实现中 root 不存在时失败。

- `MaxPathSumCalculatorTest.childNotFoundThrowsInvalidChildId`
  - 验证参考实现中 child 不存在时失败。

- `MaxPathSumCalculatorTest.deepChainDoesNotUseRecursiveCallStack`
  - 验证参考实现不使用递归调用栈。

- `CalculatorScaleTest.deepChainWithTenThousandNodesDoesNotUseRecursiveCallStack`
  - 验证 10000 深度单链树不会触发 `StackOverflowError`。

- `CalculatorScaleTest.fullBinaryTreeWith8191NodesCompletesAllCalculations`
  - 验证 8191 节点满二叉树计算正确。

- `MysqlScaleIntegrationTest.mysqlChainScaleCalculation`
  - 验证 5000/10000 节点 MySQL 外存链路可跑通。

### 3.6 命令行解析测试

- `CommandParserTest.parseCalcDepth`
  - 验证 `calc-depth` 参数解析。

- `CommandParserTest.parseCalcLongestPath`
  - 验证 `calc-longest-path` 参数解析。

- `CommandParserTest.parseCalcMaxSum`
  - 验证 `calc-max-sum` 参数解析。

- `CommandParserTest.parseInsertNode`
  - 验证 `insert-node` 参数解析。

## 4. 阅读建议

通常不需要逐个查看所有测试。建议重点关注：

1. 存储与读取测试：证明节点能落库，并通过 `tree_id + node_id` 按需读取。
2. 状态外存化主场景集成测试：证明状态表能推进最大路径和计算。
3. 算法边界测试：证明单节点、单链、负数、全负数都处理正确。
4. 规模测试：证明深树不会递归栈溢出，MySQL 外存链路可跑通。

## 5. 运行命令

普通测试：

```powershell
mvn test
```

开启 MySQL 规模测试：

```powershell
$env:RUN_DB_SCALE_TESTS="true"
$env:SCALE_NODE_COUNT="5000"
mvn test
```

如果要验证 10000 节点：

```powershell
$env:RUN_DB_SCALE_TESTS="true"
$env:SCALE_NODE_COUNT="10000"
mvn test
```



