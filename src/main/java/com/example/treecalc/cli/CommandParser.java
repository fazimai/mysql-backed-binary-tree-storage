package com.example.treecalc.cli;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;

import java.util.LinkedHashMap;
import java.util.Map;

public class CommandParser {
    public Command parse(String[] args) {
        if (args == null || args.length == 0) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "command is required");
        }
        String name = args[0];
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--") || !arg.contains("=")) {
                throw new AppException(ErrorCode.INVALID_ARGUMENT, "invalid argument: " + arg);
            }
            int index = arg.indexOf('=');
            options.put(arg.substring(2, index), arg.substring(index + 1));
        }
        return new Command(name, options);
    }

    public static class Command {
        private final String name;
        private final Map<String, String> options;

        public Command(String name, Map<String, String> options) {
            this.name = name;
            this.options = options;
        }

        public String getName() {
            return name;
        }

        public String option(String name) {
            return options.get(name);
        }
    }
}
