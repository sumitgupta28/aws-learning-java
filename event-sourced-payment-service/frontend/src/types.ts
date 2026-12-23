export type PaymentStatus =
  | "INITIATED"
  | "AUTHORIZED"
  | "AUTHORIZATION_FAILED"
  | "CAPTURED"
  | "PARTIALLY_REFUNDED"
  | "REFUNDED"
  | "CANCELLED";

export interface PaymentSummary {
  paymentId: string;
  orderId: string;
  status: PaymentStatus;
  currency: string;
  authorizedAmount: string;
  capturedAmount: string;
  refundedAmount: string;
  currentVersion: number;
  updatedAt: string;
}

export interface PaymentResponse {
  paymentId: string;
  orderId: string;
  status: PaymentStatus;
  initiatedAmount: string;
  authorizedAmount: string;
  capturedAmount: string;
  refundedAmount: string;
  currency: string;
  authorizationExpiresAt: string | null;
  version: number;
}

export interface PaymentEvent {
  globalPosition: number;
  aggregateVersion: number;
  eventId: string;
  eventType: string;
  occurredAt: string;
  payload: Record<string, unknown>;
}

export interface TimelineEntry {
  eventId: string;
  sequenceNo: number;
  eventType: string;
  summary: string;
  actorOrRef: string | null;
  occurredAt: string;
}

export interface RehydratedPayment {
  requestedVersion: number;
  currentVersion: number;
  payment: PaymentResponse;
  appliedEventTypes: string[];
}

export type OutboxStatus = "PENDING" | "PUBLISHED" | "FAILED";

export interface OutboxEvent {
  outboxId: string;
  eventId: string;
  aggregateId: string;
  eventType: string;
  status: OutboxStatus;
  retryCount: number;
  nextAttemptAt: string;
  lastError: string | null;
  publishedAt: string | null;
  createdAt: string;
}

export interface LedgerEntry {
  settlementDate: string;
  currency: string;
  grossCaptured: string;
  totalRefunded: string;
  netSettled: string;
}

export interface ProjectionCheckpoint {
  projectorName: string;
  lastGlobalPosition: number;
  latestGlobalPosition: number;
  lag: number;
  updatedAt: string;
}

export interface ProblemDetail {
  title: string;
  status: number;
  detail: string;
  code: string;
  fields?: Record<string, string>;
}
