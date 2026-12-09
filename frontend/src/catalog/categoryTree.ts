import type { CategoryView } from './catalogApi'

export const MAX_DEPTH = 3

export type CategoryNode = CategoryView & { depth: number; children?: CategoryNode[] }

/** Flat list → tree (sorted by name). Orphans (parent missing) go to the top, so nothing disappears. */
export function buildTree(list: CategoryView[]): CategoryNode[] {
  const byId = new Map<number, CategoryNode>()
  list.forEach((c) => byId.set(c.id!, { ...c, depth: 1 }))
  const roots: CategoryNode[] = []
  for (const node of byId.values()) {
    const parent = node.parentId == null ? undefined : byId.get(node.parentId)
    if (parent) (parent.children ??= []).push(node)
    else roots.push(node)
  }
  const finish = (nodes: CategoryNode[], depth: number) => {
    nodes.sort((a, b) => (a.name ?? '').localeCompare(b.name ?? ''))
    nodes.forEach((n) => {
      n.depth = depth
      if (n.children) finish(n.children, depth + 1)
    })
  }
  finish(roots, 1)
  return roots
}

/** The ids of a node and everything under it (a category can't move under any of these). */
export function subtreeIds(node: CategoryNode): Set<number> {
  const ids = new Set<number>([node.id!])
  node.children?.forEach((c) => subtreeIds(c).forEach((id) => ids.add(id)))
  return ids
}

/** Levels under a node (0 for a leaf). */
export function height(node: CategoryNode): number {
  return node.children?.length ? 1 + Math.max(...node.children.map(height)) : 0
}

export type ParentOption = { value: number; title: string; disabled: boolean; children?: ParentOption[] }

/**
 * Choices for "Parent". Disabled: the moving category and its descendants (cycle), and any parent where the
 * moving subtree wouldn't fit in 3 levels. The server checks the same rules; this only saves a round trip.
 */
export function parentOptions(tree: CategoryNode[], moving?: CategoryNode): ParentOption[] {
  const blocked = moving ? subtreeIds(moving) : new Set<number>()
  const needed = moving ? height(moving) + 1 : 1
  const map = (n: CategoryNode): ParentOption => ({
    value: n.id!,
    title: n.name ?? '',
    disabled: blocked.has(n.id!) || n.depth + needed > MAX_DEPTH || !n.active,
    children: n.children?.map(map),
  })
  return tree.map(map)
}

export type CategoryOption = { value: number; title: string; disabled: boolean; children?: CategoryOption[] }

/** Categories a product can be put in: any active one, at any level, plus the one it already has (C16). */
export function categoryOptions(tree: CategoryNode[], keep?: number): CategoryOption[] {
  const map = (n: CategoryNode): CategoryOption => ({
    value: n.id!, title: n.name ?? '', disabled: !n.active && n.id !== keep, children: n.children?.map(map),
  })
  return tree.map(map)
}