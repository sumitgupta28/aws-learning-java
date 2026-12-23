import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, paymentApi } from "../api";
import type { PaymentSummary } from "../types";
import { CommandPanel } from "./CommandPanel";

vi.mock("../api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("../api")>();
  return {
    ...actual,
    paymentApi: {
      ...actual.paymentApi,
      initiate: vi.fn(),
      authorize: vi.fn(),
      capture: vi.fn(),
      refund: vi.fn(),
      cancel: vi.fn(),
    },
  };
});

describe("CommandPanel", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("surfaces a distinct concurrency conflict banner", async () => {
    vi.mocked(paymentApi.initiate).mockRejectedValue(
      new ApiError("Payment was modified after expected version 1", 409, "OPTIMISTIC_CONCURRENCY"),
    );
    const user = userEvent.setup();

    render(<CommandPanel selected={null} onChanged={vi.fn()} />);
    await user.click(screen.getByRole("button", { name: "Initiate payment" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Concurrency conflict: Payment was modified after expected version 1",
    );
  });

  it("sends the displayed expected version with commands", async () => {
    const onChanged = vi.fn().mockResolvedValue(undefined);
    vi.mocked(paymentApi.capture).mockResolvedValue({
      paymentId: "payment-1",
      orderId: "order-1",
      status: "CAPTURED",
      initiatedAmount: "100.00",
      authorizedAmount: "100.00",
      capturedAmount: "100.00",
      refundedAmount: "0.00",
      currency: "USD",
      authorizationExpiresAt: null,
      version: 4,
    });
    const selected: PaymentSummary = {
      paymentId: "payment-1",
      orderId: "order-1",
      status: "AUTHORIZED",
      currency: "USD",
      authorizedAmount: "100.00",
      capturedAmount: "0.00",
      refundedAmount: "0.00",
      currentVersion: 2,
      updatedAt: "2026-01-10T10:00:00Z",
    };
    const user = userEvent.setup();
    render(<CommandPanel selected={selected} onChanged={onChanged} />);

    await user.clear(screen.getByLabelText("Expected version"));
    await user.type(screen.getByLabelText("Expected version"), "7");
    await user.click(screen.getByRole("button", { name: "Capture" }));

    expect(paymentApi.capture).toHaveBeenCalledWith(
      "payment-1",
      expect.objectContaining({ expectedVersion: 7 }),
    );
    expect(onChanged).toHaveBeenCalledWith("payment-1");
  });
});
