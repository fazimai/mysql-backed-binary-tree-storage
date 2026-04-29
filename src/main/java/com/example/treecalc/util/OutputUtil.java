package com.example.treecalc.util;

import com.example.treecalc.exception.AppException;

import java.util.LinkedHashMap;
import java.util.Map;

public class OutputUtil {
    private final JsonUtil jsonUtil;

    public OutputUtil(JsonUtil jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public void printSuccess(Object result) {
        if (result instanceof Map<?, ?> resultMap) {
            Map<String, Object> output = new LinkedHashMap<>();
            output.put("success", true);
            for (Map.Entry<?, ?> entry : resultMap.entrySet()) {
                output.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            System.out.println(jsonUtil.toJson(output));
            return;
        }
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("success", true);
        output.put("result", result);
        System.out.println(jsonUtil.toJson(output));
    }

    public void printError(AppException exception) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("success", false);
        output.put("errorCode", exception.getErrorCode().name());
        output.put("message", exception.getMessage());
        System.out.println(jsonUtil.toJson(output));
    }
}
