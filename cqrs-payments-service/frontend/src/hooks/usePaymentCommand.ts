import { useState } from "react";
import { paymentApi } from "../api/paymentApi";
import type {
  AuthorizeRequest,
  CommandResponse,
  RefundRequest,
  VersionedRequest,
} from "../types";

export type CommandKind = "authorize" | "capture" | "refund" | "cancel";

interface CommandInput {
  kind: CommandKind;
  paymentId?: string;
  authorize?: AuthorizeRequest;
  versioned?: VersionedRequest;
  refund?: RefundRequest;
}

export function usePaymentCommand() {
  const [result, setResult] = useState<CommandResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  async function run(input: CommandInput): Promise<void> {
    setLoading(true);
    setError(null);
    setResult(null);
    try {
      let response: CommandResponse;
      switch (input.kind) {
        case "authorize":
          response = await paymentApi.authorize(input.authorize!);
          break;
        case "capture":
          response = await paymentApi.capture(input.paymentId!, input.versioned!);
          break;
        case "refund":
          response = await paymentApi.refund(input.paymentId!, input.refund!);
          break;
        case "cancel":
          response = await paymentApi.cancel(input.paymentId!, input.versioned!);
          break;
      }
      setResult(response);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not submit payment command");
    } finally {
      setLoading(false);
    }
  }

  return { result, error, loading, run };
}
