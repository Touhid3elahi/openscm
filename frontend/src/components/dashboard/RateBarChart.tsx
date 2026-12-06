import { barWidth, formatRate } from "@/lib/report";

export type RateBar = {
  key: string;
  label: string;
  rate: number | null;
  /** Hover text with the raw numbers, e.g. "SUP001: 3 / 4". */
  detail: string;
};

/**
 * Minimal horizontal bar chart (plain HTML/CSS, no chart library): one bar per row on a 0-100% scale,
 * value printed next to each bar, native tooltip with the raw numerator/denominator.
 * Rows without data show the "no data" text instead of a bar.
 */
export function RateBarChart({ title, bars, noDataLabel }: { title: string; bars: RateBar[]; noDataLabel: string }) {
  return (
    <figure className="rounded-lg border border-slate-200 bg-white p-4">
      <figcaption className="mb-3 text-sm font-semibold text-slate-700">{title}</figcaption>
      <ul className="space-y-1">
        {bars.map((bar) => (
          <li key={bar.key} title={bar.detail} className="grid grid-cols-[6rem_1fr_4rem] items-center gap-3 py-1 text-sm">
            <span className="truncate font-mono text-slate-700">{bar.label}</span>
            <span className="relative h-3 rounded-sm bg-slate-100" aria-hidden="true">
              {bar.rate !== null && (
                <span
                  className="absolute inset-y-0 left-0 rounded-r bg-blue-700"
                  style={{ width: `${barWidth(bar.rate)}%` }}
                />
              )}
            </span>
            <span className="text-right font-mono text-slate-700">
              {bar.rate === null ? <span className="text-xs text-slate-400">{noDataLabel}</span> : formatRate(bar.rate)}
            </span>
          </li>
        ))}
      </ul>
      <div className="mt-1 grid grid-cols-[6rem_1fr_4rem] gap-3 text-xs text-slate-400" aria-hidden="true">
        <span />
        <span className="flex justify-between"><span>0%</span><span>50%</span><span>100%</span></span>
        <span />
      </div>
    </figure>
  );
}
