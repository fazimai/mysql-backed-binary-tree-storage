package com.example.treecalc.cli;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandParserTest {
    @Test
    void parseCalcDepth() {
        CommandParser.Command command = new CommandParser()
                .parse(new String[]{"calc-depth", "--tree-id=1", "--root-id=1"});

        assertEquals("calc-depth", command.getName());
        assertEquals("1", command.option("tree-id"));
        assertEquals("1", command.option("root-id"));
    }

    @Test
    void parseCalcLongestPath() {
        CommandParser.Command command = new CommandParser()
                .parse(new String[]{"calc-longest-path", "--tree-id=1", "--root-id=1"});

        assertEquals("calc-longest-path", command.getName());
        assertEquals("1", command.option("tree-id"));
        assertEquals("1", command.option("root-id"));
    }

    @Test
    void parseCalcMaxSum() {
        CommandParser.Command command = new CommandParser()
                .parse(new String[]{"calc-max-sum", "--tree-id=1", "--root-id=1"});

        assertEquals("calc-max-sum", command.getName());
        assertEquals("1", command.option("tree-id"));
        assertEquals("1", command.option("root-id"));
    }
    @Test
    void parseInsertNode() {
        CommandParser.Command command = new CommandParser()
                .parse(new String[]{"insert-node", "--tree-id=1", "--node-id=4", "--value=10", "--parent-id=2", "--side=left"});

        assertEquals("insert-node", command.getName());
        assertEquals("1", command.option("tree-id"));
        assertEquals("4", command.option("node-id"));
        assertEquals("10", command.option("value"));
        assertEquals("2", command.option("parent-id"));
        assertEquals("left", command.option("side"));
    }
}