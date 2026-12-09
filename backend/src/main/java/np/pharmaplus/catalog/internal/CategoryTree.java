package np.pharmaplus.catalog.internal;

import java.util.Map;

/** ADR-020 C17: at most MAX_DEPTH levels, no cycles. Works on the whole (small) tree as id → parentId. */
final class CategoryTree {

    static final String TOO_DEEP = "TOO_DEEP";
    static final String CYCLE = "CYCLE";

    private CategoryTree() {}

    /**
     * @param parentOf  every category id → parent id (null = top level)
     * @param node      the category being placed; null when creating
     * @param newParent where it goes; null = top level
     * @return null if allowed, otherwise TOO_DEEP or CYCLE
     */
    static String problem(Map<Long, Long> parentOf, Long node, Long newParent) {
        int parentDepth = 0;                                   // newParent's level, counted from the top
        for (Long at = newParent; at != null; at = parentOf.get(at)) {
            if (at.equals(node)) return CYCLE;                 // placing it under itself or its own descendant
            if (++parentDepth >= ProductCategory.MAX_DEPTH) return TOO_DEEP;   // also stops on corrupt loops
        }
        return parentDepth + 1 + heightBelow(parentOf, node, 0) > ProductCategory.MAX_DEPTH ? TOO_DEEP : null;
    }

    /** Levels below node (0 for a leaf or a new category). */
    private static int heightBelow(Map<Long, Long> parentOf, Long node, int level) {
        if (node == null) return 0;
        if (level >= ProductCategory.MAX_DEPTH) return ProductCategory.MAX_DEPTH;   // corrupt data: report too deep
        int height = 0;
        for (Map.Entry<Long, Long> e : parentOf.entrySet()) {
            if (node.equals(e.getValue())) height = Math.max(height, 1 + heightBelow(parentOf, e.getKey(), level + 1));
        }
        return height;
    }
}