import type { CartItem } from '../types'
import { cartTotal, formatMoney, lineTotal } from '../utils/money'
import QuantityInput from './QuantityInput'

interface Props {
  items: CartItem[]
  onUpdateQuantity: (productId: string, quantity: number) => void
  onRemove: (productId: string) => void
}

export default function CartPanel({ items, onUpdateQuantity, onRemove }: Props) {
  return (
    <section aria-labelledby="cart-heading" className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <h2 id="cart-heading" className="text-lg font-semibold text-slate-900">
        Cart
      </h2>
      {items.length === 0 ? (
        <p className="mt-2 text-sm text-slate-500">Your cart is empty.</p>
      ) : (
        <>
          <ul className="mt-3 divide-y divide-slate-100">
            {items.map(({ product, quantity }) => (
              <li key={product.productId} className="flex items-center gap-2 py-2 text-sm">
                <div className="min-w-0 flex-1">
                  <p className="truncate font-medium text-slate-800">{product.name}</p>
                  <p className="text-xs text-slate-500">{formatMoney(product.unitPrice)} each</p>
                </div>
                <label className="sr-only" htmlFor={`cart-qty-${product.productId}`}>
                  Cart quantity of {product.name}
                </label>
                <QuantityInput
                  id={`cart-qty-${product.productId}`}
                  value={quantity}
                  max={product.stockQuantity}
                  onChange={(q) => onUpdateQuantity(product.productId, q)}
                  className="w-14 rounded-md border border-slate-300 px-1.5 py-0.5"
                />
                <span className="w-20 text-right font-medium tabular-nums" data-testid={`line-total-${product.productId}`}>
                  {formatMoney(lineTotal(product.unitPrice, quantity))}
                </span>
                <button
                  type="button"
                  onClick={() => onRemove(product.productId)}
                  aria-label={`Remove ${product.name}`}
                  className="rounded px-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                >
                  ✕
                </button>
              </li>
            ))}
          </ul>
          <div className="mt-3 flex justify-between border-t border-slate-200 pt-3 font-semibold">
            <span>Total</span>
            <span data-testid="cart-total" className="tabular-nums">
              {formatMoney(cartTotal(items))}
            </span>
          </div>
        </>
      )}
    </section>
  )
}
