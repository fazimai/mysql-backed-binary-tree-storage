package com.example.treecalc.service;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.util.DbUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

public class SchemaService {
    private final DbUtil dbUtil;
    private final Path schemaPath;

    public SchemaService(DbUtil dbUtil) {
        this(dbUtil, Path.of("sql/schema.sql"));
    }

    public SchemaService(DbUtil dbUtil, Path schemaPath) {
        this.dbUtil = dbUtil;
        this.schemaPath = schemaPath;
    }

    public Map<String, Object> initSchema() {
        String sql = readSchema();
        try (Connection connection = dbUtil.getConnection();
             Statement statement = connection.createStatement()) {
            int executed = 0;
            for (String part : sql.split(";")) {
                String statementSql = part.trim();
                if (statementSql.isEmpty()) {
                    continue;
                }
                statement.execute(statementSql);
                executed++;
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("command", "init-schema");
            result.put("executedStatements", executed);
            return result;
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to initialize schema", e);
        }
    }

    private String readSchema() {
        try {
            return Files.readString(schemaPath);
        } catch (IOException e) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "failed to read schema file: " + schemaPath, e);
        }
    }
}
