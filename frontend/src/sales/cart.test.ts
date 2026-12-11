import { describe, expect, it } from 'vitest'
import { addProduct, newCart, type Cart, problemsByRow, removeLine, shortagesByRow, toRequest, updateLine } from './cart'

describe('cart', () => {
  it('gives every new cart its own clientRef', () => {
    expect(newCart().clientRef).not.toBe(newCart().clientRef)
  })

  it('adds one more when the same product and pack is scanned again', () => {
    let c = addProduct(newCart(), 7, 'Para', 70)
    c = addProduct(c, 7, 'Para', 70)
    c = addProduct(c, 7, 'Para', 71)
    expect(c.lines.map((l) => [l.packUnitId, l.qty])).toEqual([[70, 2], [71, 1]])
  })

  it('leaves rows without a pack out of the request and maps server lines back to rows', () => {
    let c = addProduct(newCart(), 1, 'A')            // no pack yet
    c = addProduct(c, 2, 'B', 20)
    c = addProduct(c, 3, 'C', 30)
    const { request, rowKeys } = toRequest(c)
    expect(request.lines?.map((l) => l.productId)).toEqual([2, 3])
    expect(rowKeys).toEqual([c.lines[1].key, c.lines[2].key])

    const { rows, sale } = problemsByRow(
      [{ line: 2, code: 'INSUFFICIENT_STOCK' }, { line: 0, code: 'PRESCRIBER_REQUIRED' }], rowKeys)
    expect(rows[c.lines[2].key]).toEqual(['INSUFFICIENT_STOCK'])
    expect(sale).toEqual(['PRESCRIBER_REQUIRED'])
    expect(shortagesByRow([{ line: 2, available: 4 }], rowKeys)).toEqual({ [c.lines[2].key]: 4 })
  })

  it('trims customer fields, carries tokens and keeps the clientRef', () => {
    let c: Cart = { ...addProduct(newCart(), 2, 'B', 20), customerName: '  Ram  ', customerPan: ' ' }
    c = updateLine(c, c.lines[0].key, { qty: 3, discountPercent: 10 })
    const { request } = toRequest(c, [{ method: 'CASH', amount: 100 }], { discount: 'tok' })
    expect(request).toMatchObject({ clientRef: c.clientRef, customerName: 'Ram', customerPan: undefined,
      discountOverrideToken: 'tok', lines: [{ qty: 3, discountPercent: 10 }] })
    expect(removeLine(c, c.lines[0].key).lines).toEqual([])
  })
})