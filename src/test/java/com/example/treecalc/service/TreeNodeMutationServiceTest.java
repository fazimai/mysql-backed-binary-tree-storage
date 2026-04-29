package com.example.treecalc.service;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.InsertNodeResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.InMemoryTreeNodeRepository;
import com.example.treecalc.util.DbUtil;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeNodeMutationServiceTest {
    @Test
    void insertOrphanNode() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        InsertNodeResult result = service.insertNode(1L, 1L, -1L, null, null);

        assertTrue(result.isInserted());
        assertEquals(1L, result.getTreeId());
        assertEquals(1L, result.getNodeId());
        assertTrue(repository.findById(1L, 1L).isPresent());
        assertEquals(-1L, repository.findById(1L, 1L).orElseThrow().getValue());
    }

    @Test
    void insertLeftChild() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 2L, null, null, null, 7L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        InsertNodeResult result = service.insertNode(1L, 4L, 10L, 2L, "left");

        assertTrue(result.isInserted());
        assertEquals("left", result.getSide());
        assertEquals(4L, repository.findById(1L, 2L).orElseThrow().getLeftChildId());
        assertEquals(2L, repository.findById(1L, 4L).orElseThrow().getParentId());
    }

    @Test
    void insertRightChild() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 2L, null, null, null, 7L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        InsertNodeResult result = service.insertNode(1L, 5L, 20L, 2L, "right");

        assertTrue(result.isInserted());
        assertEquals("right", result.getSide());
        assertEquals(5L, repository.findById(1L, 2L).orElseThrow().getRightChildId());
        assertEquals(2L, repository.findById(1L, 5L).orElseThrow().getParentId());
    }

    @Test
    void failWhenNodeAlreadyExists() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 1L, null, null, null, 1L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 1L, 2L, null, null));

        assertEquals(ErrorCode.NODE_ALREADY_EXISTS, exception.getErrorCode());
    }

    @Test
    void failWhenParentNotFound() {
        TreeNodeMutationService service = new TreeNodeMutationService(new InMemoryTreeNodeRepository(), new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 4L, 10L, 2L, "left"));

        assertEquals(ErrorCode.PARENT_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void failWhenNodeEqualsParent() {
        TreeNodeMutationService service = new TreeNodeMutationService(new InMemoryTreeNodeRepository(), new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 2L, 10L, 2L, "left"));

        assertEquals(ErrorCode.SELF_REFERENCE, exception.getErrorCode());
    }

    @Test
    void failWhenParentExistsButSideMissing() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 2L, null, null, null, 7L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 4L, 10L, 2L, null));

        assertEquals(ErrorCode.INVALID_CHILD_SIDE, exception.getErrorCode());
    }

    @Test
    void failWhenSideInvalid() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 2L, null, null, null, 7L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 4L, 10L, 2L, "middle"));

        assertEquals(ErrorCode.INVALID_CHILD_SIDE, exception.getErrorCode());
    }

    @Test
    void failWhenSideProvidedWithoutParent() {
        TreeNodeMutationService service = new TreeNodeMutationService(new InMemoryTreeNodeRepository(), new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 4L, 10L, null, "left"));

        assertEquals(ErrorCode.INVALID_CHILD_SIDE, exception.getErrorCode());
    }

    @Test
    void failWhenLeftChildOccupied() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 2L, null, 9L, null, 7L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 4L, 10L, 2L, "left"));

        assertEquals(ErrorCode.CHILD_SLOT_OCCUPIED, exception.getErrorCode());
        assertFalse(repository.findById(1L, 4L).isPresent());
    }

    @Test
    void failWhenRightChildOccupied() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1L, 2L, null, null, 9L, 7L));
        TreeNodeMutationService service = new TreeNodeMutationService(repository, new FakeDbUtil());

        AppException exception = assertThrows(AppException.class,
                () -> service.insertNode(1L, 4L, 10L, 2L, "right"));

        assertEquals(ErrorCode.CHILD_SLOT_OCCUPIED, exception.getErrorCode());
        assertFalse(repository.findById(1L, 4L).isPresent());
    }

    private TreeNodeRecord node(Long treeId, Long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        LocalDateTime now = LocalDateTime.now();
        return new TreeNodeRecord(treeId, id, parentId, leftChildId, rightChildId, value, now, now);
    }

    private static class FakeDbUtil extends DbUtil {
        @Override
        public Connection getConnection() {
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class[]{Connection.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getAutoCommit" -> true;
                        case "setAutoCommit", "commit", "rollback", "close" -> null;
                        case "isClosed" -> false;
                        default -> throw new UnsupportedOperationException(method.getName());
                    }
            );
        }
    }
}