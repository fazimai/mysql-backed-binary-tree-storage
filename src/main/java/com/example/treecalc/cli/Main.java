package com.example.treecalc.cli;

import com.example.treecalc.calculator.LongestPathCalculator;
import com.example.treecalc.calculator.MaxDepthCalculator;
import com.example.treecalc.calculator.MaxPathSumDbBackedCalculator;
import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.DepthResult;
import com.example.treecalc.model.InsertNodeResult;
import com.example.treecalc.model.LongestPathResult;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.repository.CalcNodeStateRepository;
import com.example.treecalc.repository.CalcTaskRepository;
import com.example.treecalc.repository.JdbcCalcNodeStateRepository;
import com.example.treecalc.repository.JdbcCalcTaskRepository;
import com.example.treecalc.repository.JdbcTreeNodeRepository;
import com.example.treecalc.repository.TreeNodeRepository;
import com.example.treecalc.service.DemoService;
import com.example.treecalc.service.ImportService;
import com.example.treecalc.service.TreeNodeMutationService;
import com.example.treecalc.service.SchemaService;
import com.example.treecalc.util.DbUtil;
import com.example.treecalc.util.JsonUtil;
import com.example.treecalc.util.OutputUtil;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class Main {
    public static void main(String[] args) {
        JsonUtil jsonUtil = new JsonUtil();
        OutputUtil outputUtil = new OutputUtil(jsonUtil);
        try {
            Object result = run(args, jsonUtil);
            outputUtil.printSuccess(result);
        } catch (AppException e) {
            outputUtil.printError(e);
        } catch (RuntimeException e) {
            outputUtil.printError(new AppException(ErrorCode.INVALID_ARGUMENT, e.getMessage(), e));
        } finally {
            DbUtil.shutdown();
            shutdownMySqlCleanupThread();
        }
    }

    private static Object run(String[] args, JsonUtil jsonUtil) {
        CommandParser.Command command = new CommandParser().parse(args);
        DbUtil dbUtil = new DbUtil();
        TreeNodeRepository repository = new JdbcTreeNodeRepository(dbUtil);
        CalcTaskRepository taskRepository = new JdbcCalcTaskRepository(dbUtil);
        CalcNodeStateRepository stateRepository = new JdbcCalcNodeStateRepository(dbUtil);
        SchemaService schemaService = new SchemaService(dbUtil);
        ImportService importService = new ImportService(repository, dbUtil, jsonUtil);
        MaxPathSumDbBackedCalculator maxPathSumCalculator = new MaxPathSumDbBackedCalculator(
                repository,
                taskRepository,
                stateRepository,
                dbUtil
        );
        MaxDepthCalculator maxDepthCalculator = new MaxDepthCalculator(repository);
        LongestPathCalculator longestPathCalculator = new LongestPathCalculator(repository);
        DemoService demoService = new DemoService(schemaService, importService, maxPathSumCalculator);
        TreeNodeMutationService mutationService = new TreeNodeMutationService(repository, dbUtil);

        return switch (command.getName()) {
            case "init-schema" -> schemaService.initSchema();
            case "import" -> {
                String file = command.option("file");
                if (file == null || file.isBlank()) {
                    throw new AppException(ErrorCode.INVALID_ARGUMENT, "--file is required");
                }
                yield importService.importFromFile(Path.of(file));
            }
            case "demo" -> demoService.runDemo();
            case "calc-depth" -> toMap(maxDepthCalculator.calculate(requiredTreeId(command), optionalRootId(command)));
            case "calc-longest-path" -> toMap(longestPathCalculator.calculate(requiredTreeId(command), optionalRootId(command)));
            case "calc-max-sum" -> toMap(maxPathSumCalculator.calculate(requiredTreeId(command), optionalRootId(command)));
            case "insert-node" -> toMap(mutationService.insertNode(
                    requiredTreeId(command),
                    requiredNodeId(command),
                    requiredValue(command),
                    optionalParentId(command),
                    command.option("side")
            ));
            default -> throw new AppException(ErrorCode.INVALID_ARGUMENT, "unsupported command: " + command.getName());
        };
    }

    private static Long requiredTreeId(CommandParser.Command command) {
        String value = command.option("tree-id");
        if (value == null || value.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "--tree-id is required");
        }
        return parseLong(value, "--tree-id");
    }


    private static Long requiredNodeId(CommandParser.Command command) {
        String value = command.option("node-id");
        if (value == null || value.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "--node-id is required");
        }
        return parseLong(value, "--node-id");
    }

    private static Long requiredValue(CommandParser.Command command) {
        String value = command.option("value");
        if (value == null || value.isBlank()) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "--value is required");
        }
        return parseLong(value, "--value");
    }

    private static Long optionalParentId(CommandParser.Command command) {
        String value = command.option("parent-id");
        if (value == null || value.isBlank()) {
            return null;
        }
        return parseLong(value, "--parent-id");
    }
    private static Long optionalRootId(CommandParser.Command command) {
        String value = command.option("root-id");
        if (value == null || value.isBlank()) {
            return null;
        }
        return parseLong(value, "--root-id");
    }

    private static Long parseLong(String value, String name) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, name + " must be a long: " + value, e);
        }
    }


    private static Map<String, Object> toMap(InsertNodeResult result) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("treeId", result.getTreeId());
        output.put("nodeId", result.getNodeId());
        output.put("parentId", result.getParentId());
        output.put("side", result.getSide());
        output.put("inserted", result.isInserted());
        return output;
    }
    private static Map<String, Object> toMap(DepthResult result) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("maxDepth", result.getMaxDepth());
        output.put("processedNodes", result.getProcessedNodes());
        output.put("recursive", result.isRecursive());
        output.put("loadWholeTree", result.isLoadWholeTree());
        return output;
    }

    private static Map<String, Object> toMap(LongestPathResult result) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("hasPath", result.isHasPath());
        output.put("maxLeafToLeafLength", result.getMaxLeafToLeafLength());
        output.put("processedNodes", result.getProcessedNodes());
        output.put("recursive", result.isRecursive());
        output.put("loadWholeTree", result.isLoadWholeTree());
        return output;
    }

    private static Map<String, Object> toMap(MaxPathSumResult result) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("hasPath", result.isHasPath());
        output.put("maxLeafToLeafSum", result.getMaxLeafToLeafSum());
        output.put("processedNodes", result.getProcessedNodes());
        output.put("recursive", result.isRecursive());
        output.put("loadWholeTree", result.isLoadWholeTree());
        return output;
    }

    private static void shutdownMySqlCleanupThread() {
        try {
            com.mysql.cj.jdbc.AbandonedConnectionCleanupThread.checkedShutdown();
        } catch (Throwable ignored) {
            // Cleanup must not change CLI output or mask the command result.
        }
    }
}
