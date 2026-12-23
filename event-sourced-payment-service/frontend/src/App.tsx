import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { paymentApi } from "./api";
import { CommandPanel } from "./components/CommandPanel";
import { LedgerPanel } from "./components/LedgerPanel";
import { OutboxMonitor } from "./components/OutboxMonitor";
import { PaymentInspector } from "./components/PaymentInspector";
import type { PaymentSummary } from "./types";

function App() {
  const [payments, setPayments] = useState<PaymentSummary[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [refreshToken, setRefreshToken] = useState(0);
  const [loadError, setLoadError] = useState<string | null>(null);
  const refreshInFlight = useRef(false);

  const refresh = useCallback(async (preferredPaymentId?: string) => {
    if (refreshInFlight.current) return;
    refreshInFlight.current = true;
    try {
      const nextPayments = await paymentApi.list();
      setPayments(nextPayments);
      setSelectedId((current) =>
        preferredPaymentId ??
        (current && nextPayments.some((payment) => payment.paymentId === current)
          ? current
          : nextPayments[0]?.paymentId ?? null),
      );
      setLoadError(null);
    } catch (caught) {
      setLoadError(caught instanceof Error ? caught.message : "Could not load payments");
    }
    setRefreshToken((value) => value + 1);
    refreshInFlight.current = false;
  }, []);

  useEffect(() => {
    void refresh();
    const interval = window.setInterval(() => {
      void refresh();
    }, 5_000);
    return () => window.clearInterval(interval);
  }, [refresh]);

  const selected = useMemo(
    () => payments.find((payment) => payment.paymentId === selectedId) ?? null,
    [payments, selectedId],
  );

  return (
    <main className="min-h-screen">
      <header className="border-b border-ink/10 bg-white/65 backdrop-blur-xl">
        <div className="mx-auto flex max-w-[1500px] flex-wrap items-center justify-between gap-4 px-5 py-5 lg:px-8">
          <div>
            <div className="eyebrow">PostgreSQL · Event sourcing · CQRS</div>
            <h1 className="mt-1 text-2xl font-black tracking-tight sm:text-3xl">
              Payment Event Studio
            </h1>
          </div>
          <div className="flex items-center gap-3 text-xs text-ink/55">
            <span className="flex items-center gap-2">
              <span className="h-2 w-2 rounded-full bg-moss shadow-[0_0_0_4px_rgba(31,111,80,0.12)]" />
              Live local system
            </span>
            <span className="hidden rounded-full border border-ink/10 bg-white px-3 py-1.5 font-mono sm:block">
              :5173 → :8080
            </span>
          </div>
        </div>
      </header>

      <div className="mx-auto max-w-[1500px] px-5 py-6 lg:px-8">
        {loadError && (
          <div role="alert" className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
            {loadError} Ensure the backend is available at port 8080.
          </div>
        )}
        <div className="grid gap-5 xl:grid-cols-[340px_minmax(0,1fr)]">
          <CommandPanel selected={selected} onChanged={refresh} />
          <PaymentInspector
            payments={payments}
            selected={selected}
            onSelect={setSelectedId}
            refreshToken={refreshToken}
          />
        </div>
        <div className="mt-5">
          <OutboxMonitor refreshToken={refreshToken} />
        </div>
        <div className="mt-5">
          <LedgerPanel refreshToken={refreshToken} onRebuilt={() => refresh()} />
        </div>
      </div>
    </main>
  );
}

export default App;
