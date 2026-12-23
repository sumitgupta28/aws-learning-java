import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { paymentApi } from "../api/paymentApi";
import { PaymentCard } from "../components/PaymentCard";
import type { PaymentSummary } from "../types";

export function PaymentsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const initialPaymentId = searchParams.get("paymentId") ?? "";
  const [mode, setMode] = useState<"id" | "merchant">(initialPaymentId ? "id" : "merchant");
  const [paymentId, setPaymentId] = useState(initialPaymentId);
  const [merchantId, setMerchantId] = useState("merchant-42");
  const [payments, setPayments] = useState<PaymentSummary[]>([]);
  const [selected, setSelected] = useState<PaymentSummary | null>(null);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [hasNextPage, setHasNextPage] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (initialPaymentId) {
      void loadById(initialPaymentId);
    }
  }, [initialPaymentId]);

  async function loadById(id: string): Promise<void> {
    if (!id.trim()) {
      return;
    }
    setLoading(true);
    setError(null);
    setSelected(null);
    setPayments([]);
    try {
      setSelected(await paymentApi.findById(id.trim()));
      setSearchParams({ paymentId: id.trim() });
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not load projected payment");
    } finally {
      setLoading(false);
    }
  }

  async function loadMerchant(cursor?: string | null): Promise<void> {
    if (!merchantId.trim()) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const page = await paymentApi.findByMerchant(merchantId.trim(), cursor);
      setPayments((current) => cursor ? [...current, ...page.items] : page.items);
      setSelected(null);
      setNextCursor(page.nextCursor);
      setHasNextPage(page.hasNextPage);
      setSearchParams({ merchantId: merchantId.trim() });
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not list projected payments");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="space-y-6">
      <section className="panel">
        <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
          <div>
            <p className="eyebrow">Read model</p>
            <h1 className="mt-2 text-3xl font-black tracking-tight">View projected payments</h1>
            <p className="mt-2 max-w-2xl text-sm leading-6 text-ink/60">
              Queries read only the CQRS projection. A recent command may briefly return not found while the relay
              catches up.
            </p>
          </div>
          <div className="flex rounded-xl bg-ink/5 p-1">
            <button className={mode === "id" ? "view-toggle view-toggle-active" : "view-toggle"} type="button" onClick={() => setMode("id")}>By payment</button>
            <button className={mode === "merchant" ? "view-toggle view-toggle-active" : "view-toggle"} type="button" onClick={() => setMode("merchant")}>By merchant</button>
          </div>
        </div>

        <form
          className="mt-6 flex flex-col gap-3 sm:flex-row"
          onSubmit={(event) => {
            event.preventDefault();
            if (mode === "id") {
              void loadById(paymentId);
            } else {
              void loadMerchant();
            }
          }}
        >
          <label className="sr-only" htmlFor="query-value">{mode === "id" ? "Payment ID" : "Merchant ID"}</label>
          <input
            id="query-value"
            className="input sm:max-w-xl"
            value={mode === "id" ? paymentId : merchantId}
            onChange={(event) => mode === "id" ? setPaymentId(event.target.value) : setMerchantId(event.target.value)}
            placeholder={mode === "id" ? "Payment UUID" : "Merchant ID"}
            required
          />
          <button type="submit" className="button-primary" disabled={loading}>
            {loading ? "Loading…" : "Query read model"}
          </button>
        </form>

        {error && (
          <div role="alert" className="mt-5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
            {error} If this is a new payment, wait for projection and query again.
          </div>
        )}
      </section>

      {loading && payments.length === 0 && !selected && (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3" aria-label="Loading projected payments">
          {[1, 2, 3].map((item) => <div key={item} className="h-52 animate-pulse rounded-2xl bg-white/70" />)}
        </div>
      )}

      {!loading && !error && !selected && payments.length === 0 && (
        <section className="rounded-2xl border border-dashed border-ink/20 bg-white/50 px-6 py-16 text-center">
          <p className="text-lg font-bold">No projected payments loaded</p>
          <p className="mt-2 text-sm text-ink/50">Choose a payment ID or merchant to query the read model.</p>
        </section>
      )}

      {selected && <PaymentCard payment={selected} />}

      {payments.length > 0 && (
        <section>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {payments.map((payment) => (
              <PaymentCard
                key={payment.paymentId}
                payment={payment}
                onSelect={(id) => {
                  setMode("id");
                  setPaymentId(id);
                  void loadById(id);
                }}
              />
            ))}
          </div>
          {hasNextPage && (
            <div className="mt-6 text-center">
              <button className="button-secondary" type="button" disabled={loading} onClick={() => void loadMerchant(nextCursor)}>
                {loading ? "Loading…" : "Load next page"}
              </button>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
