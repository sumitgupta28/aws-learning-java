import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { paymentApi } from "../api";
import type { PaymentSummary } from "../types";
import { PaymentInspector } from "./PaymentInspector";

vi.mock("../api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("../api")>();
  return {
    ...actual,
    paymentApi: {
      ...actual.paymentApi,
      events: vi.fn(),
      timeline: vi.fn(),
      rehydrate: vi.fn(),
    },
  };
});

describe("PaymentInspector", () => {
  const payment: PaymentSummary = {
    paymentId: "payment-1",
    orderId: "order-1",
    status: "CAPTURED",
    currency: "USD",
    authorizedAmount: "100.00",
    capturedAmount: "100.00",
    refundedAmount: "0.00",
    currentVersion: 3,
    updatedAt: "2026-01-10T10:00:00Z",
  };

  beforeEach(() => {
    vi.mocked(paymentApi.events).mockResolvedValue([
      {
        globalPosition: 1,
        aggregateVersion: 1,
        eventId: "event-1",
        eventType: "PaymentInitiated",
        occurredAt: "2026-01-10T10:00:00Z",
        payload: { orderId: "order-1" },
      },
    ]);
    vi.mocked(paymentApi.timeline).mockResolvedValue([]);
    vi.mocked(paymentApi.rehydrate).mockImplementation(async (_paymentId, version) => ({
      requestedVersion: version,
      currentVersion: 3,
      payment: {
        paymentId: "payment-1",
        orderId: "order-1",
        status: version === 1 ? "INITIATED" : "CAPTURED",
        initiatedAmount: "100.00",
        authorizedAmount: version === 1 ? "0.00" : "100.00",
        capturedAmount: version === 3 ? "100.00" : "0.00",
        refundedAmount: "0.00",
        currency: "USD",
        authorizationExpiresAt: null,
        version,
      },
      appliedEventTypes: ["PaymentInitiated"],
    }));
  });

  it("loads event payloads and requests the selected time-travel version", async () => {
    const user = userEvent.setup();
    render(
      <PaymentInspector
        payments={[payment]}
        selected={payment}
        onSelect={vi.fn()}
        refreshToken={0}
      />,
    );

    expect(await screen.findByText("v1 · PaymentInitiated")).toBeInTheDocument();
    await user.click(screen.getByText("v1 · PaymentInitiated"));
    expect(screen.getByText(/"orderId": "order-1"/)).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText("Rehydrate to version"), {
      target: { value: "1" },
    });
    await waitFor(() =>
      expect(paymentApi.rehydrate).toHaveBeenCalledWith("payment-1", 1),
    );
  });
});
