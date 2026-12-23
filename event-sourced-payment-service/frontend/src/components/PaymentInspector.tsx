import { useEffect, useState } from "react";
import { paymentApi } from "../api";
import type {
  PaymentEvent,
  PaymentSummary,
  RehydratedPayment,
  TimelineEntry,
} from "../types";
import { StatusPill } from "./StatusPill";

interface PaymentInspectorProps {
  payments: PaymentSummary[];
  selected: PaymentSummary | null;
  onSelect: (paymentId: string) => void;
  refreshToken: number;
}

function money(value: string, currency: string) {
  return `${value} ${currency}`;
}

export function PaymentInspector({
  payments,
  selected,
  onSelect,
  refreshToken,
}: PaymentInspectorProps) {
  const [events, setEvents] = useState<PaymentEvent[]>([]);
  const [timeline, setTimeline] = useState<TimelineEntry[]>([]);
  const [version, setVersion] = useState(1);
  const [rehydrated, setRehydrated] = useState<RehydratedPayment | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!selected) {
      setEvents([]);
      setTimeline([]);
      setRehydrated(null);
      return;
    }
    setVersion(selected.currentVersion);
    let active = true;
    Promise.all([
      paymentApi.events(selected.paymentId),
      paymentApi.timeline(selected.paymentId),
    ])
      .then(([nextEvents, nextTimeline]) => {
        if (!active) return;
        setEvents(nextEvents);
        setTimeline(nextTimeline);
        setError(null);
      })
      .catch((caught) => {
        if (active) setError(caught instanceof Error ? caught.message : "Could not load events");
      });
    return () => {
      active = false;
    };
  }, [selected?.paymentId, selected?.currentVersion, refreshToken]);

  useEffect(() => {
    if (!selected || !version) return;
    let active = true;
    paymentApi
      .rehydrate(selected.paymentId, version)
      .then((value) => {
        if (active) setRehydrated(value);
      })
      .catch((caught) => {
        if (active) setError(caught instanceof Error ? caught.message : "Could not rehydrate");
      });
    return () => {
      active = false;
    };
  }, [selected?.paymentId, version, refreshToken]);

  return (
    <section className="panel min-w-0" aria-labelledby="payments-heading">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="eyebrow">CQRS read model</p>
          <h2 id="payments-heading" className="mt-1 text-xl font-bold">
            Payment summary
          </h2>
        </div>
        <span className="text-xs text-ink/50">{payments.length} projected payments</span>
      </div>

      {error && (
        <div role="alert" className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-800">
          {error}
        </div>
      )}

      <div className="mt-4 max-h-64 overflow-auto rounded-xl border border-ink/10">
        <table className="w-full text-left text-sm">
          <thead className="sticky top-0 bg-paper text-xs uppercase tracking-wide text-ink/55">
            <tr>
              <th className="px-3 py-2">Order</th>
              <th className="px-3 py-2">Status</th>
              <th className="px-3 py-2">Captured</th>
              <th className="px-3 py-2">Version</th>
            </tr>
          </thead>
          <tbody>
            {payments.map((payment) => (
              <tr
                key={payment.paymentId}
                className={`cursor-pointer border-t border-ink/5 transition hover:bg-moss/5 ${
                  selected?.paymentId === payment.paymentId ? "bg-moss/10" : ""
                }`}
                onClick={() => onSelect(payment.paymentId)}
              >
                <td className="px-3 py-3 font-semibold">{payment.orderId}</td>
                <td className="px-3 py-3"><StatusPill value={payment.status} /></td>
                <td className="px-3 py-3 font-mono text-xs">
                  {money(payment.capturedAmount, payment.currency)}
                </td>
                <td className="px-3 py-3 font-mono">v{payment.currentVersion}</td>
              </tr>
            ))}
            {payments.length === 0 && (
              <tr>
                <td colSpan={4} className="px-3 py-8 text-center text-sm text-ink/50">
                  Initiate a payment to populate the projection.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {selected && (
        <div className="mt-5 grid gap-5 xl:grid-cols-[1.05fr_0.95fr]">
          <div>
            <div className="flex items-center justify-between">
              <h3 className="font-bold">Immutable event stream</h3>
              <span className="font-mono text-xs text-ink/50">{selected.paymentId.slice(0, 8)}</span>
            </div>
            <div className="mt-3 space-y-3 border-l-2 border-moss/20 pl-4">
              {events.map((event) => (
                <details key={event.eventId} className="group relative rounded-lg border border-ink/10 bg-white p-3">
                  <span className="absolute -left-[1.4rem] top-4 h-3 w-3 rounded-full border-2 border-white bg-moss" />
                  <summary className="cursor-pointer list-none">
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-sm font-bold">v{event.aggregateVersion} · {event.eventType}</span>
                      <span className="text-[11px] text-ink/45">#{event.globalPosition}</span>
                    </div>
                    <p className="mt-1 text-xs text-ink/50">
                      {timeline.find((entry) => entry.sequenceNo === event.aggregateVersion)?.summary}
                    </p>
                  </summary>
                  <pre className="mt-3 overflow-auto rounded bg-ink p-3 text-xs text-lime">
                    {JSON.stringify(event.payload, null, 2)}
                  </pre>
                </details>
              ))}
            </div>
          </div>

          <div className="rounded-xl bg-ink p-4 text-white">
            <p className="text-xs font-bold uppercase tracking-[0.18em] text-lime">
              Time-travel inspector
            </p>
            <div className="mt-4 flex items-center justify-between">
              <span className="text-sm">Aggregate version</span>
              <span className="font-mono text-lg font-bold text-lime">v{version}</span>
            </div>
            <input
              aria-label="Rehydrate to version"
              className="mt-3 w-full accent-lime"
              type="range"
              min={1}
              max={selected.currentVersion}
              value={version}
              onChange={(event) => setVersion(Number(event.target.value))}
            />
            {rehydrated && (
              <div className="mt-5">
                <StatusPill value={rehydrated.payment.status} />
                <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
                  <div><dt className="text-white/50">Authorized</dt><dd className="font-mono">{rehydrated.payment.authorizedAmount}</dd></div>
                  <div><dt className="text-white/50">Captured</dt><dd className="font-mono">{rehydrated.payment.capturedAmount}</dd></div>
                  <div><dt className="text-white/50">Refunded</dt><dd className="font-mono">{rehydrated.payment.refundedAmount}</dd></div>
                  <div><dt className="text-white/50">Events folded</dt><dd className="font-mono">{rehydrated.requestedVersion}</dd></div>
                </dl>
                <ol className="mt-4 list-decimal space-y-1 pl-5 text-xs text-white/65">
                  {rehydrated.appliedEventTypes.map((type, index) => (
                    <li key={`${type}-${index}`}>{type}</li>
                  ))}
                </ol>
              </div>
            )}
          </div>
        </div>
      )}
    </section>
  );
}
