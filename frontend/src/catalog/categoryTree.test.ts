import { describe, expect, it } from 'vitest'
import { buildTree, parentOptions } from './categoryTree'

const FLAT = [
  { id: 1, code: 'MED', name: 'Medicines', active: true, version: 0 },
  { id: 2, parentId: 1, code: 'ANALG', name: 'Analgesics', active: true, version: 0 },
  { id: 3, parentId: 2, code: 'NSAID', name: 'NSAIDs', active: true, version: 0 },
  { id: 4, code: 'BABY', name: 'Baby care', active: true, version: 0 },
  { id: 5, parentId: 99, code: 'LOST', name: 'Orphan', active: true, version: 0 },
]

describe('categoryTree', () => {
  it('nests by parent, sorts by name, sets depth and keeps orphans at the top', () => {
    const tree = buildTree(FLAT)
    expect(tree.map((n) => n.name)).toEqual(['Baby care', 'Medicines', 'Orphan'])
    const nsaid = tree[1].children![0].children![0]
    expect(nsaid.name).toBe('NSAIDs')
    expect(nsaid.depth).toBe(3)
  })

  it('offers only parents that keep the tree acyclic and within 3 levels', () => {
    const tree = buildTree(FLAT)
    const analgesics = tree[1].children![0]                  // has one level below it
    const options = parentOptions(tree, analgesics)
    const flat = (o: typeof options): typeof options => o.flatMap((x) => [x, ...flat(x.children ?? [])])
    const disabled = Object.fromEntries(flat(options).map((o) => [o.title, o.disabled]))

    expect(disabled['Baby care']).toBe(false)               // 1 + 2 levels = 3: fits
    expect(disabled['Analgesics']).toBe(true)               // itself
    expect(disabled['NSAIDs']).toBe(true)                   // its own child
    expect(disabled['Medicines']).toBe(false)               // where it is now
  })
})