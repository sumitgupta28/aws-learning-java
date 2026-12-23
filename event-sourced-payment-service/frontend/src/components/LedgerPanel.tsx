import { useCallback, useEffect, useRef, useState } from "react";
import { paymentApi } from "../api";
import type { LedgerEntry, ProjectionCheckpoint } from "../types";

interface LedgerPanelProps {
  refreshToken: number;
  onRebuilt: () => Promise<void>;
}

export function LedgerPanel({ refreshToken, onRebuilt }: LedgerPanelProps) {
  const [ledger, setLedger] = useState<LedgerEntry[]>([]);
  const [checkpoint, setCheckpoint] = useState<ProjectionCheckpoint | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const refreshInFlight = useRef(false);

  const refresh = useCallback(async () => {
    if (refreshInFlight.current) return;
    refreshInFlight.current = true;
    try {
      const [nextLedger, nextCheckpoint] = await Promise.all([
        paymentApi.ledger(),
        paymentApi.checkpoint(),
      ]);
      setLedger(nextLedger);
      setCheckpoint(nextCheckpoint);
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Could not load projections");
    } finally {
      refreshInFlight.current = false;
    }
  }, []);

  useEffect(() => {
    void refresh();
    const interval = window.setInterval(() => {
      void refresh();
    }, 3_000);
    return () => window.clearInterval(interval);
  }, [refresh, refreshToken]);

  return (
    <section className="panel" aria-labelledby="ledger-heading">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="eyebrow">Read model operations</p>
          <h2 id="ledger-heading" className="mt-1 text-xl font-bold">
            Settlement & projections
          </h2>
        </div>
        <button
          type="button"
          className="button-secondary"
          disabled={busy}
          onClick={async () => {
            if (!window.confirm("Truncate and rebuild all payment projections?")) return;
            setBusy(true);
            setMessage(null);
            try {
              const result = await paymentApi.rebuild();
              await onRebuilt();
              setMessage(`Replayed ${result.processedCount} events`);
            } catch (caught) {
              setMessage(caught instanceof Error ? caught.message : "Projection rebuild failed");
            } finally {
              setBusy(false);
            }
          }}
        >
          {busy ? "Rebuilding..." : "Rebuild projections"}
        </button>
      </div>

      <div className="mt-5 grid gap-4 md:grid-cols-[0.7fr_1.3fr]">
        <div className="rounded-xl bg-moss p-4 text-white">
          <p className="text-xs font-bold uppercase tracking-[0.18em] text-lime">
            Projection checkpoint
          </p>
          {checkpoint ? (
            <>
              <p className="mt-3 font-mono text-3xl font-bold">
                {checkpoint.lastGlobalPosition}
                <span className="text-base text-white/45"> / {checkpoint.latestGlobalPosition}</span>
              </p>
              <p className="mt-2 text-sm text-white/70">
                {checkpoint.lag === 0 ? "Caught up" : `${checkpoint.lag} event${checkpoint.lag === 1 ? "" : "s"} behind`}
              </p>
              <p className="mt-4 text-[11px] text-white/45">
                {checkpoint.projectorName}
              </p>
            </>
          ) : (
            <p className="mt-3 text-sm text-white/70">Loading checkpoint...</p>
          )}
        </div>

        <div className="overflow-auto rounded-xl border border-ink/10">
          <table className="w-full text-left text-sm">
            <thead className="bg-paper text-xs uppercase tracking-wide text-ink/55">
              <tr>
                <th className="px-3 py-2">Date</th>
                <th className="px-3 py-2">Currency</th>
                <th className="px-3 py-2 text-right">Captured</th>
                <th className="px-3 py-2 text-right">Refunded</th>
                <th className="px-3 py-2 text-right">Net</th>
              </tr>
            </thead>
            <tbody>
              {ledger.map((row) => (
                <tr key={`${row.settlementDate}-${row.currency}`} className="border-t border-ink/5">
                  <td className="px-3 py-3 font-medium">{row.settlementDate}</td>
                  <td className="px-3 py-3">{row.currency}</td>
                  <td className="px-3 py-3 text-right font-mono">{row.grossCaptured}</td>
                  <td className="px-3 py-3 text-right font-mono">{row.totalRefunded}</td>
                  <td className="px-3 py-3 text-right font-mono font-bold text-moss">{row.netSettled}</td>
                </tr>
              ))}
              {ledger.length === 0 && (
                <tr>
                  <td colSpan={5} className="px-3 py-8 text-center text-sm text-ink/45">
                    Capture and refund events will populate this ledger.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
      {message && <p role="status" className="mt-3 text-sm font-medium text-moss">{message}</p>}
    </section>
  );
}
