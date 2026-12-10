package com.rs.gridservice.service.impl;

import com.rs.gridservice.entity.CollectionItemEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Bozuk (dongulu / sahipsiz) veriye karsi sonlu kalma korumalari -- ozel yardimcilar yansima ile cagrilir. */
class JpaCollectionItemServiceImplCorruptDataTest {

    private static CollectionItemEntity folder(String id, String parentId) {
        return CollectionItemEntity.builder().id(id).projectId("p").parentId(parentId)
                .kind(CollectionItemEntity.KIND_FOLDER).name(id).sortOrder(0).build();
    }

    private static Map<String, CollectionItemEntity> cycle() {
        Map<String, CollectionItemEntity> byId = new HashMap<>();
        byId.put("A", folder("A", "B"));
        byId.put("B", folder("B", "A"));
        return byId;
    }

    private static Object call(String name, Class<?>[] types, Object... args) throws Exception {
        Method m = JpaCollectionItemServiceImpl.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(null, args);
    }

    @Test
    void validateParentTerminatesOnCyclicParentChain() throws Exception {
        // A -> B -> A ...; tasinan "Z" zincirde yok: dongu korumasi (guard) devreye girip sonlanmali.
        call("validateParent", new Class<?>[]{Map.class, String.class, String.class}, cycle(), "A", "Z");
    }

    @Test
    void depthOfTerminatesOnCycle() throws Exception {
        int depth = (int) call("depthOf", new Class<?>[]{Map.class, String.class}, cycle(), "A");
        assertThat(depth).isGreaterThan(0);
    }

    @Test
    void depthOfStopsAtMissingParent() throws Exception {
        int depth = (int) call("depthOf", new Class<?>[]{Map.class, String.class}, new HashMap<String, CollectionItemEntity>(), "ghost");
        assertThat(depth).isZero();
    }

    @Test
    void heightIsBoundedByLimitOnCycle() throws Exception {
        List<CollectionItemEntity> all = new ArrayList<>(cycle().values());
        Map<String, List<CollectionItemEntity>> children = new HashMap<>();
        for (CollectionItemEntity e : all) {
            children.computeIfAbsent(e.getParentId(), k -> new ArrayList<>()).add(e);
        }
        int height = (int) call("height", new Class<?>[]{String.class, Map.class, int.class, int.class}, "A", children, 0, all.size());
        assertThat(height).isGreaterThan(0);
    }
}
