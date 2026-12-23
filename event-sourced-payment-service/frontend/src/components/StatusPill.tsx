interface StatusPillProps {
  value: string;
}

const colors: Record<string, string> = {
  PENDING: "bg-amber-100 text-amber-800",
  PUBLISHED: "bg-emerald-100 text-emerald-800",
  FAILED: "bg-red-100 text-red-800",
  INITIATED: "bg-sky-100 text-sky-800",
  AUTHORIZED: "bg-violet-100 text-violet-800",
  CAPTURED: "bg-emerald-100 text-emerald-800",
  PARTIALLY_REFUNDED: "bg-orange-100 text-orange-800",
  REFUNDED: "bg-emerald-50 text-emerald-900",
  CANCELLED: "bg-slate-100 text-slate-700",
  AUTHORIZATION_FAILED: "bg-red-100 text-red-800",
};

export function StatusPill({ value }: StatusPillProps) {
  return (
    <span
      className={`inline-flex rounded-full px-2.5 py-1 text-[11px] font-bold tracking-wide ${
        colors[value] ?? "bg-slate-100 text-slate-700"
      }`}
    >
      {value.replaceAll("_", " ")}
    </span>
  );
}
