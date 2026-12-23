import type {
  LedgerEntry,
  OutboxEvent,
  OutboxStatus,
  PaymentEvent,
  PaymentResponse,
  PaymentSummary,
  ProblemDetail,
  ProjectionCheckpoint,
  RehydratedPayment,
  TimelineEntry,
} from "./types";

const apiBase = import.meta.env.VITE_API_URL ?? "";

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status: number,
    public readonly code: string,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${apiBase}${path}`, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...init?.headers,
    },
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({
      title: "Request failed",
      status: response.status,
      detail: "The server returned an error",
      code: "REQUEST_FAILED",
    }))) as ProblemDetail;
    const fieldErrors = problem.fields ? `: ${Object.values(problem.fields).join(", ")}` : "";
    throw new ApiError(
      `${problem.detail ?? problem.title}${fieldErrors}`,
      problem.status ?? response.status,
      problem.code ?? "REQUEST_FAILED",
    );
  }
  return response.json() as Promise<T>;
}

function mutation<T>(path: string, body: unknown): Promise<T> {
  return request<T>(path, { method: "POST", body: JSON.stringify(body) });
}

export const paymentApi = {
  list: () => request<PaymentSummary[]>("/api/payments"),
  get: (paymentId: string) => request<PaymentSummary>(`/api/payments/${paymentId}`),
  events: (paymentId: string) => request<PaymentEvent[]>(`/api/payments/${paymentId}/events`),
  timeline: (paymentId: string) =>
    request<TimelineEntry[]>(`/api/payments/${paymentId}/timeline`),
  rehydrate: (paymentId: string, version: number) =>
    request<RehydratedPayment>(`/api/payments/${paymentId}/rehydrate?toVersion=${version}`),
  initiate: (body: {
    orderId: string;
    amount: string;
    currency: string;
    idempotencyKey: string;
  }) => mutation<PaymentResponse>("/api/payments", body),
  authorize: (paymentId: string, body: unknown) =>
    mutation<PaymentResponse>(`/api/payments/${paymentId}/authorize`, body),
  capture: (paymentId: string, body: unknown) =>
    mutation<PaymentResponse>(`/api/payments/${paymentId}/capture`, body),
  refund: (paymentId: string, body: unknown) =>
    mutation<PaymentResponse>(`/api/payments/${paymentId}/refund`, body),
  cancel: (paymentId: string, body: unknown) =>
    mutation<PaymentResponse>(`/api/payments/${paymentId}/cancel`, body),
  outbox: (status?: OutboxStatus) =>
    request<OutboxEvent[]>(`/api/admin/outbox${status ? `?status=${status}` : ""}`),
  relayNow: () =>
    mutation<{ operation: string; processedCount: number }>("/api/admin/outbox/relay-now", {}),
  simulateFailure: (enabled: boolean, failureCount = -1) =>
    mutation<{ enabled: boolean; failureCount: number }>(
      "/api/admin/outbox/simulate-failure",
      { enabled, failureCount },
    ),
  ledger: () => request<LedgerEntry[]>("/api/ledger/daily"),
  checkpoint: () =>
    request<ProjectionCheckpoint>("/api/admin/projections/checkpoint"),
  rebuild: () =>
    mutation<{ operation: string; processedCount: number }>(
      "/api/admin/projections/rebuild",
      {},
    ),
};
