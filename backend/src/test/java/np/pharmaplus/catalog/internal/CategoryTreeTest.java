package np.pharmaplus.catalog.internal;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static np.pharmaplus.catalog.internal.CategoryTree.*;
import static org.assertj.core.api.Assertions.assertThat;

class CategoryTreeTest {

    /** 1 → 2 → 3 (three levels), 4 on its own. */
    private static Map<Long, Long> tree() {
        Map<Long, Long> parentOf = new HashMap<>();
        parentOf.put(1L, null);
        parentOf.put(2L, 1L);
        parentOf.put(3L, 2L);
        parentOf.put(4L, null);
        return parentOf;
    }

    @Test
    void newCategoriesUpToTheThirdLevel() {
        assertThat(problem(tree(), null, null)).isNull();
        assertThat(problem(tree(), null, 2L)).isNull();
        assertThat(problem(tree(), null, 3L)).isEqualTo(TOO_DEEP);
    }

    @Test
    void movingCountsTheSubtreeBelow() {
        assertThat(problem(tree(), 4L, 2L)).isNull();
        assertThat(problem(tree(), 4L, 3L)).isEqualTo(TOO_DEEP);
        assertThat(problem(tree(), 1L, 4L)).isEqualTo(TOO_DEEP);     // 1 has two levels below it
        assertThat(problem(tree(), 2L, null)).isNull();
    }

    @Test
    void noCycles() {
        assertThat(problem(tree(), 1L, 1L)).isEqualTo(CYCLE);
        assertThat(problem(tree(), 2L, 3L)).isEqualTo(CYCLE);
        assertThat(problem(tree(), 1L, 3L)).isEqualTo(CYCLE);
    }

    @Test
    void corruptLoopsInStoredDataDoNotHang() {
        Map<Long, Long> loop = new HashMap<>();
        loop.put(1L, 2L);
        loop.put(2L, 1L);
        assertThat(problem(loop, null, 1L)).isEqualTo(TOO_DEEP);
    }
}