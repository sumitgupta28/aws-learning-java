export type PaymentStatus =
  | "AUTHORIZED"
  | "CAPTURED"
  | "PARTIALLY_REFUNDED"
  | "REFUNDED"
  | "CANCELLED";

export interface CommandResponse {
  paymentId: string;
  version: number;
  status: PaymentStatus;
  acceptedAt: string;
}

export interface PaymentSummary {
  paymentId: string;
  merchantId: string;
  orderId: string;
  amountCents: number;
  capturedCents: number;
  refundedCents: number;
  netSettledCents: number;
  currency: string;
  status: PaymentStatus;
  lastEventType: string;
  lastVersion: number;
  createdAt: string;
  updatedAt: string;
  projectedAt: string;
}

export interface PaymentPage {
  items: PaymentSummary[];
  nextCursor: string | null;
  hasNextPage: boolean;
}

export interface AuthorizeRequest {
  merchantId: string;
  orderId: string;
  amountCents: number;
  currency: string;
  idempotencyKey: string;
}

export interface VersionedRequest {
  expectedVersion: number;
}

export interface RefundRequest extends VersionedRequest {
  refundedCents: number;
}

export interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  fields?: Record<string, string>;
}
