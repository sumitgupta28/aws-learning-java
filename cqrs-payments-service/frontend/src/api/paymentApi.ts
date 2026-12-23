import type {
  AuthorizeRequest,
  CommandResponse,
  PaymentPage,
  PaymentSummary,
  ProblemDetail,
  RefundRequest,
  VersionedRequest,
} from "../types";

const commandsBase = "/api/v1/commands/payments";
const queriesBase = "/api/v1/queries/payments";

async function request<T>(url: string, options?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(url, {
      ...options,
      headers: {
        "Content-Type": "application/json",
        ...options?.headers,
      },
    });
  } catch {
    throw new Error("Backend is unavailable. Start the CQRS payment service and try again.");
  }

  const text = await response.text();
  let body: T | ProblemDetail | null = null;
  if (text) {
    try {
      body = JSON.parse(text) as T | ProblemDetail;
    } catch {
      if (!response.ok) {
        throw new Error(
          `Backend returned an invalid response (${response.status}). Check the backend service.`,
        );
      }
      throw new Error("Backend returned invalid JSON.");
    }
  }

  if (!response.ok) {
    const problem = body as ProblemDetail | null;
    const fieldErrors = problem?.fields ? Object.values(problem.fields).join(", ") : null;
    throw new Error(
      fieldErrors
        ?? problem?.detail
        ?? `Backend request failed (${response.status}).`,
    );
  }
  if (body === null) {
    throw new Error("Backend returned an empty response.");
  }
  return body as T;
}

export const paymentApi = {
  authorize(payload: AuthorizeRequest): Promise<CommandResponse> {
    return request(`${commandsBase}/authorize`, {
      method: "POST",
      body: JSON.stringify(payload),
    });
  },

  capture(paymentId: string, payload: VersionedRequest): Promise<CommandResponse> {
    return request(`${commandsBase}/${paymentId}/capture`, {
      method: "POST",
      body: JSON.stringify(payload),
    });
  },

  refund(paymentId: string, payload: RefundRequest): Promise<CommandResponse> {
    return request(`${commandsBase}/${paymentId}/refund`, {
      method: "POST",
      body: JSON.stringify(payload),
    });
  },

  cancel(paymentId: string, payload: VersionedRequest): Promise<CommandResponse> {
    return request(`${commandsBase}/${paymentId}/cancel`, {
      method: "POST",
      body: JSON.stringify(payload),
    });
  },

  findById(paymentId: string): Promise<PaymentSummary> {
    return request(`${queriesBase}/${encodeURIComponent(paymentId)}`);
  },

  findByMerchant(merchantId: string, cursor?: string | null): Promise<PaymentPage> {
    const parameters = new URLSearchParams({
      merchantId,
      limit: "10",
    });
    if (cursor) {
      parameters.set("cursor", cursor);
    }
    return request(`${queriesBase}?${parameters.toString()}`);
  },
};
