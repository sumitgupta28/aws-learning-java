import { useState } from 'react'
import type { Product } from '../types'
import { formatMoney } from '../utils/money'
import QuantityInput from './QuantityInput'

interface Props {
  products: Product[]
  /** Quantity of each product already in the cart, used to bound what can still be added. */
  inCart: Record<string, number>
  onAdd: (product: Product, quantity: number) => void
}

export default function ProductCatalog({ products, inCart, onAdd }: Props) {
  return (
    <section aria-labelledby="catalog-heading">
      <h2 id="catalog-heading" className="mb-3 text-lg font-semibold text-slate-900">
        Products
      </h2>
      <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {products.map((p) => (
          <ProductCard key={p.productId} product={p} remaining={p.stockQuantity - (inCart[p.productId] ?? 0)} onAdd={onAdd} />
        ))}
      </ul>
    </section>
  )
}

function ProductCard({ product, remaining, onAdd }: { product: Product; remaining: number; onAdd: Props['onAdd'] }) {
  const [quantity, setQuantity] = useState(1)
  const soldOut = remaining <= 0
  const qty = Math.min(Math.max(quantity, 1), Math.max(remaining, 1))

  return (
    <li className="flex flex-col rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="flex items-start justify-between gap-2">
        <h3 className="font-medium text-slate-900">{product.name}</h3>
        <span className="shrink-0 font-semibold text-slate-900">{formatMoney(product.unitPrice, product.currency)}</span>
      </div>
      <p className="mt-1 text-xs uppercase tracking-wide text-slate-400">
        {product.category} · {product.sku}
      </p>
      <p className="mt-2 flex-1 text-sm text-slate-600">{product.description}</p>
      <p className={`mt-2 text-xs ${remaining <= 3 ? 'text-amber-600' : 'text-slate-500'}`}>
        {soldOut ? 'All stock is in your cart' : `${remaining} available`}
      </p>
      <div className="mt-3 flex items-center gap-2">
        <label className="sr-only" htmlFor={`qty-${product.productId}`}>
          Quantity of {product.name}
        </label>
        <QuantityInput
          id={`qty-${product.productId}`}
          value={qty}
          max={Math.max(remaining, 1)}
          disabled={soldOut}
          onChange={setQuantity}
          className="w-16 rounded-md border border-slate-300 px-2 py-1 text-sm disabled:bg-slate-100"
        />
        <button
          type="button"
          disabled={soldOut}
          onClick={() => {
            onAdd(product, qty)
            setQuantity(1)
          }}
          aria-label={`Add ${product.name} to cart`}
          className="flex-1 rounded-md bg-indigo-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-indigo-500 disabled:cursor-not-allowed disabled:bg-slate-300"
        >
          Add to cart
        </button>
      </div>
    </li>
  )
}
