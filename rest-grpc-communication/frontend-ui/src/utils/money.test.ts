import { describe, expect, it } from 'vitest'
import { cartTotal, formatMoney, lineTotal, roundCents } from './money'
import { PRODUCTS } from '../data/products'

describe('money', () => {
  it('avoids float drift in line and cart totals', () => {
    const lamp = PRODUCTS.find((p) => p.productId === 'p-7')!
    const keyboard = PRODUCTS.find((p) => p.productId === 'p-1')!
    expect(45.2 * 3).not.toBe(135.6)
    expect(lineTotal(45.2, 3)).toBe(135.6)
    expect(lineTotal(89.99, 3)).toBe(269.97)
    expect(cartTotal([{ product: lamp, quantity: 3 }, { product: keyboard, quantity: 3 }])).toBe(405.57)
  })

  it('rounds to cents and formats USD', () => {
    expect(roundCents(1.005)).toBe(1.01)
    expect(roundCents(0.1 + 0.2)).toBe(0.3)
    expect(formatMoney(39.98)).toBe('$39.98')
  })
})
