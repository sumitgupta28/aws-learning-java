import type { CartItem } from '../types'

/** Rounds to whole cents, avoiding binary float drift (e.g. 14.1 * 3 = 42.300000000000004). */
export function roundCents(amount: number): number {
  return Math.round((amount + Number.EPSILON) * 100) / 100
}

/** Works in integer cents so sums of many lines never drift. */
export function lineTotal(unitPrice: number, quantity: number): number {
  return Math.round(unitPrice * 100) * quantity / 100
}

export function cartTotal(items: CartItem[]): number {
  const cents = items.reduce((sum, item) => sum + Math.round(item.product.unitPrice * 100) * item.quantity, 0)
  return cents / 100
}

export function formatMoney(amount: number, currency = 'USD'): string {
  return new Intl.NumberFormat('en-US', { style: 'currency', currency }).format(amount)
}
