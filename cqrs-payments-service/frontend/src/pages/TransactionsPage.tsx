import { useState } from "react";
import { Link } from "react-router-dom";
import { usePaymentCommand, type CommandKind } from "../hooks/usePaymentCommand";

const commandLabels: Record<CommandKind, string> = {
  authorize: "Authorize payment",
  capture: "Capture payment",
  refund: "Refund payment",
  cancel: "Cancel payment",
};

export function TransactionsPage() {
  const [kind, setKind] = useState<CommandKind>("authorize");
  const [merchantId, setMerchantId] = useState("merchant-42");
  const [orderId, setOrderId] = useState("order-1001");
  const [amountCents, setAmountCents] = useState("12500");
  const [currency, setCurrency] = useState("USD");
  const [idempotencyKey, setIdempotencyKey] = useState("merchant-42:order-1001");
  const [paymentId, setPaymentId] = useState("");
  const [expectedVersion, setExpectedVersion] = useState("1");
  const [refundedCents, setRefundedCents] = useState("2500");
  const { result, error, loading, run } = usePaymentCommand();

  async function submit(event: React.FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (kind === "authorize") {
      await run({
        kind,
        authorize: {
          merchantId,
          orderId,
          amountCents: Number(amountCents),
          currency,
          idempotencyKey,
        },
      });
      return;
    }
    if (kind === "refund") {
      await run({
        kind,
        paymentId,
        refund: {
          expectedVersion: Number(expectedVersion),
          refundedCents: Number(refundedCents),
        },
      });
      return;
    }
    await run({
      kind,
      paymentId,
      versioned: { expectedVersion: Number(expectedVersion) },
    });
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_360px]">
      <section className="panel">
        <p className="eyebrow">Write model</p>
        <h1 className="mt-2 text-3xl font-black tracking-tight">Post a payment transaction</h1>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-ink/60">
          Commands return <strong>202 Accepted</strong>. The read model is updated asynchronously by the transactional
          outbox relay.
        </p>

        <div className="mt-6 grid grid-cols-2 gap-2 sm:grid-cols-4" role="tablist" aria-label="Payment command">
          {(Object.keys(commandLabels) as CommandKind[]).map((command) => (
            <button
              key={command}
              type="button"
              role="tab"
              aria-selected={kind === command}
              className={kind === command ? "button-primary" : "button-secondary"}
              onClick={() => setKind(command)}
            >
              {command}
            </button>
          ))}
        </div>

        <form className="mt-7 space-y-5" onSubmit={submit}>
          {kind === "authorize" ? (
            <div className="grid gap-5 sm:grid-cols-2">
              <Field label="Merchant ID">
                <input className="input" value={merchantId} onChange={(event) => setMerchantId(event.target.value)} required />
              </Field>
              <Field label="Order ID">
                <input className="input" value={orderId} onChange={(event) => setOrderId(event.target.value)} required />
              </Field>
              <Field label="Amount in cents">
                <input className="input" type="number" min="1" value={amountCents} onChange={(event) => setAmountCents(event.target.value)} required />
              </Field>
              <Field label="Currency">
                <input className="input" value={currency} maxLength={3} onChange={(event) => setCurrency(event.target.value.toUpperCase())} required />
              </Field>
              <div className="sm:col-span-2">
                <Field label="Idempotency key">
                  <input className="input font-mono text-xs" value={idempotencyKey} onChange={(event) => setIdempotencyKey(event.target.value)} required />
                </Field>
              </div>
            </div>
          ) : (
            <div className="grid gap-5 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <Field label="Payment ID">
                  <input className="input font-mono text-xs" value={paymentId} onChange={(event) => setPaymentId(event.target.value)} placeholder="Paste payment UUID" required />
                </Field>
              </div>
              <Field label="Expected version">
                <input className="input" type="number" min="1" value={expectedVersion} onChange={(event) => setExpectedVersion(event.target.value)} required />
              </Field>
              {kind === "refund" && (
                <Field label="Refunded cents">
                  <input className="input" type="number" min="1" value={refundedCents} onChange={(event) => setRefundedCents(event.target.value)} required />
                </Field>
              )}
            </div>
          )}

          {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">{error}</div>}

          <button type="submit" className="button-primary min-w-44" disabled={loading}>
            {loading ? "Submitting…" : commandLabels[kind]}
          </button>
        </form>
      </section>

      <aside className="space-y-5">
        <section className="panel">
          <p className="eyebrow">Request notes</p>
          <dl className="mt-4 space-y-4 text-sm">
            <div>
              <dt className="font-bold">Minor units</dt>
              <dd className="mt-1 text-ink/55">12,500 cents represents 125.00 in the selected currency.</dd>
            </div>
            <div>
              <dt className="font-bold">Optimistic concurrency</dt>
              <dd className="mt-1 text-ink/55">Capture, refund, and cancel require the latest command version.</dd>
            </div>
            <div>
              <dt className="font-bold">Idempotency</dt>
              <dd className="mt-1 text-ink/55">Repeating an identical authorization returns the existing payment.</dd>
            </div>
          </dl>
        </section>

        {result && (
          <section className="panel border-emerald/20 bg-emerald-50" aria-live="polite">
            <p className="eyebrow">Command accepted</p>
            <h2 className="mt-2 text-xl font-black">{result.status}</h2>
            <p className="mt-2 font-mono text-xs break-all text-ink/60">{result.paymentId}</p>
            <p className="mt-2 text-sm text-ink/60">Accepted version {result.version}</p>
            <Link className="button-primary mt-5 inline-flex" to={`/payments?paymentId=${encodeURIComponent(result.paymentId)}`}>
              View projected payment
            </Link>
          </section>
        )}
      </aside>
    </div>
  );
}

interface FieldProps {
  label: string;
  children: React.ReactNode;
}

function Field({ label, children }: FieldProps) {
  return (
    <label className="block text-sm font-semibold text-ink/70">
      <span className="mb-2 block">{label}</span>
      {children}
    </label>
  );
}
