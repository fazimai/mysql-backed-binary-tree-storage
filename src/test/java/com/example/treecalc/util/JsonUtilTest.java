package com.example.treecalc.util;

import com.example.treecalc.dto.ImportTreeRequest;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonUtilTest {
    @Test
    void readSampleTreeJson() {
        ImportTreeRequest request = new JsonUtil().read(Path.of("examples/sample-tree.json"), ImportTreeRequest.class);

        assertEquals(1L, request.getTreeId());
        assertEquals(1L, request.getRootId());
        assertEquals(3, request.getNodes().size());
    }
}
