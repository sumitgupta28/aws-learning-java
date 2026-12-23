import type { PaymentStatus } from "../types";

interface StatusBadgeProps {
  status: PaymentStatus;
}

const statusClasses: Record<PaymentStatus, string> = {
  AUTHORIZED: "bg-blue-50 text-blue-700 ring-blue-200",
  CAPTURED: "bg-emerald-50 text-emerald-700 ring-emerald-200",
  PARTIALLY_REFUNDED: "bg-amber-50 text-amber-800 ring-amber-200",
  REFUNDED: "bg-violet-50 text-violet-700 ring-violet-200",
  CANCELLED: "bg-slate-100 text-slate-600 ring-slate-200",
};

export function StatusBadge({ status }: StatusBadgeProps) {
  return (
    <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-bold ring-1 ${statusClasses[status]}`}>
      {status.replaceAll("_", " ")}
    </span>
  );
}
