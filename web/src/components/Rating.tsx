export function Rating({ value, count }: { value: number; count?: number }) {
  const rounded = Math.round(value * 2) / 2;
  return (
    <div className="flex items-center gap-1 text-sm" aria-label={`Rated ${value.toFixed(1)} out of 5${count !== undefined ? ` from ${count} reviews` : ""}`}>
      <span className="font-semibold text-amber-700">{value ? value.toFixed(1) : "New"}</span>
      <span aria-hidden className="text-amber-500">{"★".repeat(Math.floor(rounded))}{rounded % 1 ? "½" : ""}</span>
      {count !== undefined && count > 0 && <span className="text-xs text-slate-500">({count.toLocaleString("en-IN")})</span>}
    </div>
  );
}
