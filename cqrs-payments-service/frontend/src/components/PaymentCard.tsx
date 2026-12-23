import type { PaymentSummary } from "../types";
import { StatusBadge } from "./StatusBadge";

interface PaymentCardProps {
  payment: PaymentSummary;
  onSelect?: (paymentId: string) => void;
}

export function PaymentCard({ payment, onSelect }: PaymentCardProps) {
  return (
    <article className="rounded-2xl border border-ink/10 bg-white p-5 shadow-sm transition hover:-translate-y-0.5 hover:shadow-panel">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="text-xs font-bold uppercase tracking-[0.16em] text-ink/45">Order</p>
          <h3 className="mt-1 font-mono text-sm font-semibold">{payment.orderId}</h3>
        </div>
        <StatusBadge status={payment.status} />
      </div>

      <dl className="mt-5 grid grid-cols-2 gap-4 text-sm">
        <div>
          <dt className="text-xs text-ink/45">Authorized</dt>
          <dd className="mt-1 font-semibold">{formatMoney(payment.amountCents, payment.currency)}</dd>
        </div>
        <div>
          <dt className="text-xs text-ink/45">Net settled</dt>
          <dd className="mt-1 font-semibold text-emerald">{formatMoney(payment.netSettledCents, payment.currency)}</dd>
        </div>
        <div>
          <dt className="text-xs text-ink/45">Payment ID</dt>
          <dd className="mt-1 truncate font-mono text-xs" title={payment.paymentId}>{payment.paymentId}</dd>
        </div>
        <div>
          <dt className="text-xs text-ink/45">Read version</dt>
          <dd className="mt-1 font-mono text-xs">v{payment.lastVersion}</dd>
        </div>
      </dl>

      <div className="mt-5 flex items-center justify-between border-t border-ink/10 pt-4">
        <span className="text-xs text-ink/45">{payment.lastEventType}</span>
        {onSelect && (
          <button type="button" className="text-sm font-bold text-emerald hover:underline" onClick={() => onSelect(payment.paymentId)}>
            Inspect
          </button>
        )}
      </div>
    </article>
  );
}

function formatMoney(cents: number, currency: string): string {
  return new Intl.NumberFormat("en-US", {
    style: "currency",
    currency,
  }).format(cents / 100);
}
