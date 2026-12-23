import { afterEach, describe, expect, it, vi } from "vitest";
import { paymentApi } from "./paymentApi";

describe("paymentApi error responses", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("reports a useful message for an empty proxy error response", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response("", { status: 500 })));

    await expect(paymentApi.authorize({
      merchantId: "merchant-42",
      orderId: "order-1001",
      amountCents: 12500,
      currency: "USD",
      idempotencyKey: "merchant-42:order-1001",
    })).rejects.toThrow("Backend request failed (500).");
  });

  it("reports a useful message for an HTML proxy error response", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response(
      "<html>proxy failure</html>",
      { status: 502, headers: { "Content-Type": "text/html" } },
    )));

    await expect(paymentApi.findById("payment-id"))
      .rejects.toThrow("Backend returned an invalid response (502).");
  });

  it("reports when the backend cannot be reached", async () => {
    vi.stubGlobal("fetch", vi.fn().mockRejectedValue(new TypeError("Failed to fetch")));

    await expect(paymentApi.findById("payment-id"))
      .rejects.toThrow("Backend is unavailable.");
  });
});
