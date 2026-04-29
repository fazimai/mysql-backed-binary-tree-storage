package com.example.treecalc.service;

import com.example.treecalc.calculator.MaxPathSumDbBackedCalculator;
import com.example.treecalc.model.MaxPathSumResult;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class DemoService {
    private final SchemaService schemaService;
    private final ImportService importService;
    private final MaxPathSumDbBackedCalculator maxPathSumCalculator;

    public DemoService(SchemaService schemaService, ImportService importService,
                       MaxPathSumDbBackedCalculator maxPathSumCalculator) {
        this.schemaService = schemaService;
        this.importService = importService;
        this.maxPathSumCalculator = maxPathSumCalculator;
    }

    public Map<String, Object> runDemo() {
        schemaService.initSchema();
        Map<String, Object> importResult = importService.importFromFile(Path.of("examples/sample-tree.json"));
        Long treeId = (Long) importResult.get("treeId");
        Long rootId = (Long) importResult.get("rootId");
        MaxPathSumResult result = maxPathSumCalculator.calculate(treeId, rootId);

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("treeId", treeId);
        output.put("rootId", rootId);
        output.put("sampleTree", "(-1, left=2, right=-1)");
        output.put("hasPath", result.isHasPath());
        output.put("maxLeafToLeafSum", result.getMaxLeafToLeafSum());
        output.put("processedNodes", result.getProcessedNodes());
        output.put("recursive", result.isRecursive());
        output.put("loadWholeTree", result.isLoadWholeTree());
        return output;
    }
}
