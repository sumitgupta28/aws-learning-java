import { useEffect, useState } from "react";
import { ApiError, paymentApi } from "../api";
import type { PaymentSummary } from "../types";
import { StatusPill } from "./StatusPill";

interface CommandPanelProps {
  selected: PaymentSummary | null;
  onChanged: (paymentId?: string) => Promise<void>;
}

function messageFor(error: unknown): string {
  if (error instanceof ApiError) {
    return `${error.status === 409 ? "Concurrency conflict" : error.code}: ${error.message}`;
  }
  return error instanceof Error ? error.message : "The request failed";
}

export function CommandPanel({ selected, onChanged }: CommandPanelProps) {
  const [orderId, setOrderId] = useState("order-demo-001");
  const [amount, setAmount] = useState("100.00");
  const [currency, setCurrency] = useState("USD");
  const [idempotencyKey, setIdempotencyKey] = useState("payment-demo-001");
  const [expectedVersion, setExpectedVersion] = useState(1);
  const [commandAmount, setCommandAmount] = useState("100.00");
  const [reference, setReference] = useState("provider-ref-001");
  const [reason, setReason] = useState("dashboard request");
  const [simulateDecline, setSimulateDecline] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setExpectedVersion(selected?.currentVersion ?? 1);
    if (selected) {
      setCurrency(selected.currency);
    }
  }, [selected]);

  async function run(action: () => Promise<unknown>, paymentId?: string) {
    setBusy(true);
    setError(null);
    try {
      await action();
      await onChanged(paymentId);
    } catch (caught) {
      setError(messageFor(caught));
    } finally {
      setBusy(false);
    }
  }

  const baseCommand = {
    expectedVersion,
    currency,
  };

  return (
    <section className="panel" aria-labelledby="command-heading">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="eyebrow">Write model</p>
          <h2 id="command-heading" className="mt-1 text-xl font-bold">
            Command & Control
          </h2>
        </div>
        {selected && <StatusPill value={selected.status} />}
      </div>

      {error && (
        <div
          role="alert"
          className="mt-4 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm font-medium text-red-800"
        >
          {error}
        </div>
      )}

      <div className="mt-5 grid grid-cols-2 gap-3">
        <label className="col-span-2 text-xs font-semibold text-ink/70">
          Order ID
          <input className="input mt-1" value={orderId} onChange={(event) => setOrderId(event.target.value)} />
        </label>
        <label className="text-xs font-semibold text-ink/70">
          Amount
          <input
            className="input mt-1"
            inputMode="decimal"
            value={amount}
            onChange={(event) => setAmount(event.target.value)}
          />
        </label>
        <label className="text-xs font-semibold text-ink/70">
          Currency
          <input className="input mt-1" value={currency} onChange={(event) => setCurrency(event.target.value.toUpperCase())} />
        </label>
        <label className="col-span-2 text-xs font-semibold text-ink/70">
          Idempotency key
          <input
            className="input mt-1"
            value={idempotencyKey}
            onChange={(event) => setIdempotencyKey(event.target.value)}
          />
        </label>
      </div>
      <button
        type="button"
        className="button-primary mt-3 w-full"
        disabled={busy}
        onClick={() =>
          run(async () => {
            const payment = await paymentApi.initiate({
              orderId,
              amount,
              currency,
              idempotencyKey,
            });
            await onChanged(payment.paymentId);
          })
        }
      >
        Initiate payment
      </button>

      <div className="my-5 border-t border-ink/10" />

      <div className="grid grid-cols-2 gap-3">
        <label className="text-xs font-semibold text-ink/70">
          Expected version
          <input
            aria-label="Expected version"
            className="input mt-1"
            type="number"
            min={1}
            value={expectedVersion}
            onChange={(event) => setExpectedVersion(Number(event.target.value))}
          />
        </label>
        <label className="text-xs font-semibold text-ink/70">
          Command amount
          <input
            className="input mt-1"
            inputMode="decimal"
            value={commandAmount}
            onChange={(event) => setCommandAmount(event.target.value)}
          />
        </label>
        <label className="col-span-2 text-xs font-semibold text-ink/70">
          Provider reference
          <input className="input mt-1" value={reference} onChange={(event) => setReference(event.target.value)} />
        </label>
        <label className="col-span-2 text-xs font-semibold text-ink/70">
          Reason
          <input className="input mt-1" value={reason} onChange={(event) => setReason(event.target.value)} />
        </label>
      </div>

      <label className="mt-4 flex items-center gap-2 text-sm font-medium">
        <input
          type="checkbox"
          checked={simulateDecline}
          onChange={(event) => setSimulateDecline(event.target.checked)}
        />
        Simulate authorization decline
      </label>

      <div className="mt-4 grid grid-cols-2 gap-2">
        <button
          type="button"
          className="button-primary"
          disabled={!selected || busy}
          onClick={() =>
            run(
              () =>
                paymentApi.authorize(selected!.paymentId, {
                  ...baseCommand,
                  authorizationRef: reference,
                  authorizedAmount: commandAmount,
                  expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
                  simulateDecline,
                  declineCode: simulateDecline ? "SIMULATED_DECLINE" : null,
                  reason: simulateDecline ? reason : null,
                }),
              selected?.paymentId,
            )
          }
        >
          {simulateDecline ? "Decline authorization" : "Authorize"}
        </button>
        <button
          type="button"
          className="button-secondary"
          disabled={!selected || busy}
          onClick={() =>
            run(
              () =>
                paymentApi.capture(selected!.paymentId, {
                  ...baseCommand,
                  captureRef: reference,
                  capturedAmount: commandAmount,
                }),
              selected?.paymentId,
            )
          }
        >
          Capture
        </button>
        <button
          type="button"
          className="button-secondary"
          disabled={!selected || busy}
          onClick={() =>
            run(
              () =>
                paymentApi.refund(selected!.paymentId, {
                  ...baseCommand,
                  refundRef: reference,
                  refundedAmount: commandAmount,
                  reason,
                }),
              selected?.paymentId,
            )
          }
        >
          Refund
        </button>
        <button
          type="button"
          className="button-secondary border-ember/30 text-ember hover:border-ember"
          disabled={!selected || busy}
          onClick={() =>
            run(
              () =>
                paymentApi.cancel(selected!.paymentId, {
                  expectedVersion,
                  reason,
                }),
              selected?.paymentId,
            )
          }
        >
          Cancel
        </button>
      </div>
    </section>
  );
}
