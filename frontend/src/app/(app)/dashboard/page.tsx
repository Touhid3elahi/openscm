import Link from "next/link";
import { KpiTile } from "@/components/dashboard/KpiTile";
import { RateBarChart } from "@/components/dashboard/RateBarChart";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { fetchReportSummary, fetchSupplierReport } from "@/lib/api";
import { getLang, t, type Key, type Lang } from "@/lib/i18n";
import {
  formatAmounts,
  formatHours,
  formatRate,
  parseSortDir,
  parseSortKey,
  sortSuppliers,
  type SortDir,
  type SortKey,
  type StatusCount,
} from "@/lib/report";

export const dynamic = "force-dynamic";

type SearchParams = {
  from?: string;
  to?: string;
  sort?: string;
  dir?: string;
};

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

const STATUS_LABELS: Record<string, Key> = {
  DRAFT: "statusDraft",
  SUBMITTED: "statusSubmitted",
  APPROVED: "statusApproved",
  REJECTED: "statusRejected",
  PARTIALLY_RECEIVED: "statusPartiallyReceived",
  RECEIVED: "statusReceived",
};

const INVOICE_STATUS_LABELS: Record<string, Key> = {
  RECEIVED: "statusInvoiceReceived",
  MATCHED: "statusInvoiceMatched",
  ON_HOLD: "statusInvoiceOnHold",
  APPROVED_FOR_PAYMENT: "statusInvoiceApprovedForPayment",
  REJECTED: "statusInvoiceRejected",
};

const EDI_STATUS_LABELS: Record<string, Key> = {
  GENERATED: "ediStatusGenerated",
  SENT: "ediStatusSent",
  FAILED: "ediStatusFailed",
  RECEIVED: "ediStatusReceived",
  PROCESSED: "ediStatusProcessed",
};

const COLUMNS: { key: SortKey; label: Key; numeric: boolean }[] = [
  { key: "supplier", label: "supplier", numeric: false },
  { key: "poCount", label: "kpiPoCount", numeric: true },
  { key: "onTimeDeliveryRate", label: "kpiOnTime", numeric: true },
  { key: "fillRate", label: "kpiFillRate", numeric: true },
  { key: "invoiceHoldRate", label: "kpiHoldRate", numeric: true },
  { key: "avgApprovalLeadTimeHours", label: "kpiLeadTime", numeric: true },
  { key: "asnExceptionRate", label: "kpiAsnException", numeric: true },
];

function label(map: Record<string, Key>, value: string, lang: Lang): string {
  const key = map[value];
  return key ? t(key, lang) : value;
}

function sortHref(from: string, to: string, key: SortKey, currentKey: SortKey, currentDir: SortDir): string {
  const qs = new URLSearchParams();
  if (from) qs.set("from", from);
  if (to) qs.set("to", to);
  qs.set("sort", key);
  qs.set("dir", key === currentKey && currentDir === "asc" ? "desc" : "asc");
  return `/dashboard?${qs.toString()}`;
}

function StatusList({ title, counts, labels, lang }: {
  title: string;
  counts: StatusCount[];
  labels: Record<string, Key>;
  lang: Lang;
}) {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4">
      <h3 className="mb-2 text-sm font-semibold text-slate-700">{title}</h3>
      {counts.length === 0 ? (
        <p className="text-sm text-slate-500">{t("noData", lang)}</p>
      ) : (
        <dl className="space-y-1 text-sm">
          {counts.map((c) => (
            <div key={c.status} className="flex justify-between gap-3">
              <dt className="text-slate-600">{label(labels, c.status, lang)}</dt>
              <dd className="font-mono">{c.count}</dd>
            </div>
          ))}
        </dl>
      )}
    </div>
  );
}

export default async function DashboardPage({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const sp = await searchParams;
  const fromParam = sp.from && ISO_DATE.test(sp.from) ? sp.from : "";
  const toParam = sp.to && ISO_DATE.test(sp.to) ? sp.to : "";
  const sortKey = parseSortKey(sp.sort);
  const sortDir = parseSortDir(sp.dir);

  const [report, summary, lang] = await Promise.all([
    fetchSupplierReport({ from: fromParam, to: toParam }),
    fetchReportSummary(),
    getLang(),
  ]);
  const loaded = report !== null && report !== "invalid_range" ? report : null;
  // The form shows the range the backend actually used (its default is the last 90 days).
  const from = loaded?.from ?? fromParam;
  const to = loaded?.to ?? toParam;

  return (
    <section className="space-y-6">
      <h1 className="text-xl font-bold">{t("dashboard", lang)}</h1>

      <form method="GET" className="flex flex-wrap items-end gap-3 rounded-lg border border-slate-200 bg-white p-4">
        <div className="flex flex-col gap-1">
          <label htmlFor="from" className="text-xs font-medium text-slate-600">{t("reportFrom", lang)}</label>
          <Input id="from" name="from" type="date" defaultValue={from} className="w-44 bg-white" />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="to" className="text-xs font-medium text-slate-600">{t("reportTo", lang)}</label>
          <Input id="to" name="to" type="date" defaultValue={to} className="w-44 bg-white" />
        </div>
        <input type="hidden" name="sort" value={sortKey} />
        <input type="hidden" name="dir" value={sortDir} />
        <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
          {t("reportApply", lang)}
        </Button>
      </form>

      {report === null && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      )}
      {report === "invalid_range" && (
        <p role="alert" className="rounded border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
          {t("reportInvalidRange", lang)}
        </p>
      )}

      {loaded && (
        <>
          <div>
            <h2 className="mb-2 text-sm font-semibold text-slate-700">
              {t("supplierPerformance", lang)} · {t("reportPeriod", lang)} {loaded.from} – {loaded.to}
            </h2>
            <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
              <KpiTile
                label={t("kpiPoCount", lang)}
                value={String(loaded.totals.poCount)}
                detail={formatAmounts(loaded.totals.poAmounts).join(" / ") || undefined}
              />
              <KpiTile
                label={t("kpiOnTime", lang)}
                value={formatRate(loaded.totals.onTimeDeliveryRate)}
                detail={`${loaded.totals.onTimeReceiptCount} / ${loaded.totals.receiptCount}`}
              />
              <KpiTile label={t("kpiFillRate", lang)} value={formatRate(loaded.totals.fillRate)} />
              <KpiTile
                label={t("kpiHoldRate", lang)}
                value={formatRate(loaded.totals.invoiceHoldRate)}
                detail={`${loaded.totals.heldInvoiceCount} / ${loaded.totals.invoiceCount}`}
              />
              <KpiTile
                label={t("kpiLeadTime", lang)}
                value={formatHours(loaded.totals.avgApprovalLeadTimeHours)}
                detail={`n = ${loaded.totals.approvalCount}`}
              />
              <KpiTile
                label={t("kpiAsnException", lang)}
                value={formatRate(loaded.totals.asnExceptionRate)}
                detail={`${loaded.totals.asnExceptionCount} / ${loaded.totals.asnCount}`}
              />
            </div>
          </div>

          {loaded.suppliers.length === 0 ? (
            <p className="rounded-lg border border-slate-200 bg-white p-4 text-sm text-slate-500">
              {t("noReportData", lang)}
            </p>
          ) : (
            <div className="grid gap-4 xl:grid-cols-[2fr_1fr]">
              <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
                <table className="w-full min-w-[56rem] text-sm">
                  <thead className="bg-slate-100 text-left text-slate-600">
                    <tr>
                      {COLUMNS.map((col) => {
                        const active = col.key === sortKey;
                        return (
                          <th
                            key={col.key}
                            className={`px-3 py-2 ${col.numeric ? "text-right" : ""}`}
                            aria-sort={active ? (sortDir === "asc" ? "ascending" : "descending") : "none"}
                          >
                            <Link href={sortHref(fromParam, toParam, col.key, sortKey, sortDir)} className="hover:underline">
                              {t(col.label, lang)}
                              {active && (
                                <span aria-label={t(sortDir === "asc" ? "sortAscending" : "sortDescending", lang)}>
                                  {sortDir === "asc" ? " ▲" : " ▼"}
                                </span>
                              )}
                            </Link>
                          </th>
                        );
                      })}
                      <th className="px-3 py-2 text-right">{t("poAmount", lang)}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {sortSuppliers(loaded.suppliers, sortKey, sortDir).map((s) => (
                      <tr key={s.supplierCode} className="border-t border-slate-100 hover:bg-slate-50">
                        <td className="px-3 py-2">
                          <div className="font-mono">{s.supplierCode}</div>
                          {s.supplierName && <div className="text-xs text-slate-500">{s.supplierName}</div>}
                        </td>
                        <td className="px-3 py-2 text-right font-mono">{s.poCount}</td>
                        <td className="px-3 py-2 text-right font-mono" title={`${s.onTimeReceiptCount} / ${s.receiptCount}`}>
                          {formatRate(s.onTimeDeliveryRate)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono" title={`${s.receivedQty} / ${s.orderedQty}`}>
                          {formatRate(s.fillRate)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono" title={`${s.heldInvoiceCount} / ${s.invoiceCount}`}>
                          {formatRate(s.invoiceHoldRate)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono" title={`n = ${s.approvalCount}`}>
                          {formatHours(s.avgApprovalLeadTimeHours)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono" title={`${s.asnExceptionCount} / ${s.asnCount}`}>
                          {formatRate(s.asnExceptionRate)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono">
                          {formatAmounts(s.poAmounts).map((a) => <div key={a}>{a}</div>)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <RateBarChart
                title={t("chartOnTimeTitle", lang)}
                noDataLabel={t("noData", lang)}
                bars={sortSuppliers(loaded.suppliers, "supplier", "asc").map((s) => ({
                  key: s.supplierCode ?? "",
                  label: s.supplierCode ?? "",
                  rate: s.onTimeDeliveryRate,
                  detail: `${s.supplierCode}${s.supplierName ? ` ${s.supplierName}` : ""}: ${s.onTimeReceiptCount} / ${s.receiptCount}`,
                }))}
              />
            </div>
          )}
          <p className="text-xs text-slate-500">{t("metricDefinitions", lang)}</p>
        </>
      )}

      <div>
        <h2 className="mb-2 text-sm font-semibold text-slate-700">{t("currentStatus", lang)}</h2>
        {summary === null ? (
          report !== null && (
            <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
              {t("backendDown", lang)}
            </p>
          )
        ) : (
          <div className="grid gap-4 md:grid-cols-3">
            <StatusList title={t("posByStatus", lang)} counts={summary.purchaseOrders} labels={STATUS_LABELS} lang={lang} />
            <StatusList title={t("invoicesByStatus", lang)} counts={summary.invoices} labels={INVOICE_STATUS_LABELS} lang={lang} />
            <div className="rounded-lg border border-slate-200 bg-white p-4">
              <h3 className="mb-2 text-sm font-semibold text-slate-700">{t("ediLast30Days", lang)}</h3>
              {summary.ediMessages.length === 0 ? (
                <p className="text-sm text-slate-500">{t("noMessages", lang)}</p>
              ) : (
                <table className="w-full text-sm">
                  <thead className="text-left text-xs text-slate-500">
                    <tr>
                      <th className="py-1">{t("transactionSet", lang)}</th>
                      <th className="py-1">{t("direction", lang)}</th>
                      <th className="py-1">{t("status", lang)}</th>
                      <th className="py-1 text-right">{t("count", lang)}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {summary.ediMessages.map((m) => (
                      <tr key={`${m.direction}-${m.transactionSet}-${m.status}`} className="border-t border-slate-100">
                        <td className="py-1 font-mono">{m.transactionSet}</td>
                        <td className="py-1">{t(m.direction === "IN" ? "directionIn" : "directionOut", lang)}</td>
                        <td className="py-1">{label(EDI_STATUS_LABELS, m.status, lang)}</td>
                        <td className="py-1 text-right font-mono">{m.count}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </div>
        )}
      </div>
    </section>
  );
}
