import { useCallback, useEffect, useRef, useState } from "react";
import { paymentApi } from "../api";
import type { OutboxEvent, OutboxStatus } from "../types";
import { StatusPill } from "./StatusPill";

interface OutboxMonitorProps {
  refreshToken: number;
}

const statuses: Array<OutboxStatus | "ALL"> = [
  "ALL",
  "PENDING",
  "PUBLISHED",
  "FAILED",
];

export function OutboxMonitor({ refreshToken }: OutboxMonitorProps) {
  const [rows, setRows] = useState<OutboxEvent[]>([]);
  const [filter, setFilter] = useState<OutboxStatus | "ALL">("ALL");
  const [failureEnabled, setFailureEnabled] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const refreshInFlight = useRef(false);

  const refresh = useCallback(async () => {
    if (refreshInFlight.current) return;
    refreshInFlight.current = true;
    try {
      setRows(await paymentApi.outbox());
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Could not load outbox");
    } finally {
      refreshInFlight.current = false;
    }
  }, []);

  useEffect(() => {
    void refresh();
    const interval = window.setInterval(() => {
      void refresh();
    }, 2_500);
    return () => window.clearInterval(interval);
  }, [refresh, refreshToken]);

  async function operate(action: () => Promise<unknown>, text: string) {
    setBusy(true);
    try {
      await action();
      setMessage(text);
      await refresh();
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Outbox operation failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel min-w-0" aria-labelledby="outbox-heading">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="eyebrow">Transactional delivery</p>
          <h2 id="outbox-heading" className="mt-1 text-xl font-bold">
            Outbox relay monitor
          </h2>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            className={`button-secondary ${
              failureEnabled ? "border-ember/50 bg-ember/10 text-ember" : ""
            }`}
            disabled={busy}
            onClick={() =>
              operate(async () => {
                const next = !failureEnabled;
                await paymentApi.simulateFailure(next, -1);
                setFailureEnabled(next);
              }, failureEnabled ? "Failure simulation disabled" : "Failure simulation enabled")
            }
          >
            {failureEnabled ? "Stop simulated failure" : "Simulate downstream failure"}
          </button>
          <button
            type="button"
            className="button-primary"
            disabled={busy}
            onClick={() =>
              operate(paymentApi.relayNow, "Outbox relay batch completed")
            }
          >
            Run relay now
          </button>
        </div>
      </div>

      <div className="mt-4 flex flex-wrap items-center gap-2">
        {statuses.map((status) => (
          <button
            type="button"
            key={status}
            onClick={() => setFilter(status)}
            className={`rounded-full px-3 py-1.5 text-xs font-bold ${
              filter === status ? "bg-ink text-white" : "bg-ink/5 text-ink/60"
            }`}
          >
            {status}
            <span className="ml-1.5 font-mono text-[10px] opacity-65">
              {status === "ALL" ? rows.length : rows.filter((row) => row.status === status).length}
            </span>
          </button>
        ))}
        {message && <span role="status" className="ml-auto text-xs font-medium text-moss">{message}</span>}
      </div>

      <div className="mt-4 overflow-auto rounded-xl border border-ink/10">
        <table className="w-full text-left text-xs">
          <thead className="bg-paper uppercase tracking-wide text-ink/55">
            <tr>
              <th className="px-3 py-2">Event</th>
              <th className="px-3 py-2">Status</th>
              <th className="px-3 py-2">Retries</th>
              <th className="px-3 py-2">Last error / published</th>
            </tr>
          </thead>
          <tbody>
            {rows
              .filter((row) => filter === "ALL" || row.status === filter)
              .map((row) => (
              <tr key={row.outboxId} className="border-t border-ink/5 align-top">
                <td className="px-3 py-3">
                  <div className="font-bold">{row.eventType}</div>
                  <div className="mt-1 font-mono text-[10px] text-ink/40">
                    {row.eventId.slice(0, 18)}
                  </div>
                </td>
                <td className="px-3 py-3"><StatusPill value={row.status} /></td>
                <td className="px-3 py-3 font-mono">{row.retryCount}</td>
                <td className="max-w-xs px-3 py-3 text-ink/60">
                  {row.lastError ?? (row.publishedAt ? new Date(row.publishedAt).toLocaleString() : "Awaiting relay")}
                </td>
              </tr>
            ))}
            {rows.filter((row) => filter === "ALL" || row.status === filter).length === 0 && (
              <tr>
                <td colSpan={4} className="px-3 py-8 text-center text-sm text-ink/45">
                  No matching outbox rows.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}
