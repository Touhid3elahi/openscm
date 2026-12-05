import Link from "next/link";
import { InvoiceStatusBadge } from "@/components/invoice/InvoiceStatusBadge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { fetchInvoices } from "@/lib/api";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

type SearchParams = {
  poNo?: string;
  status?: string;
  page?: string;
};

const STATUSES = [
  ["RECEIVED", "statusInvoiceReceived"],
  ["MATCHED", "statusInvoiceMatched"],
  ["ON_HOLD", "statusInvoiceOnHold"],
  ["APPROVED_FOR_PAYMENT", "statusInvoiceApprovedForPayment"],
  ["REJECTED", "statusInvoiceRejected"],
] as const;

function buildPageHref(poNo: string, status: string, page: number): string {
  const qs = new URLSearchParams();
  if (poNo) qs.set("poNo", poNo);
  if (status) qs.set("status", status);
  if (page > 0) qs.set("page", String(page));
  const s = qs.toString();
  return s ? `/invoices?${s}` : "/invoices";
}

export default async function InvoicesPage({
  searchParams,
}: {
  searchParams: Promise<SearchParams>;
}) {
  const sp = await searchParams;
  const poNo = sp.poNo?.trim() ?? "";
  const status = STATUSES.some(([value]) => value === sp.status) ? (sp.status ?? "") : "";
  const parsedPage = Number.parseInt(sp.page ?? "0", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 0 ? parsedPage : 0;

  const [invoicesPage, lang] = await Promise.all([
    fetchInvoices({ poNo, status, page, size: 20 }),
    getLang(),
  ]);

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-bold">
          {t("invoice", lang)} / {t("invoices", lang)}
        </h1>
        <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
          <Link href="/invoices/new">{t("newInvoice", lang)}</Link>
        </Button>
      </div>

      <form
        method="GET"
        className="flex flex-wrap items-end gap-3 rounded-lg border border-slate-200 bg-white p-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="poNo" className="text-xs font-medium text-slate-600">
            {t("poNo", lang)}
          </label>
          <Input id="poNo" name="poNo" defaultValue={poNo} className="w-56 bg-white font-mono" />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="status" className="text-xs font-medium text-slate-600">
            {t("status", lang)}
          </label>
          <select
            id="status"
            name="status"
            defaultValue={status}
            className="h-9 rounded-md border border-slate-200 bg-white px-3 text-sm"
          >
            <option value="">{t("all", lang)}</option>
            {STATUSES.map(([value, label]) => (
              <option key={value} value={value}>
                {t(label, lang)}
              </option>
            ))}
          </select>
        </div>
        <div className="flex items-center gap-2">
          <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            {t("search", lang)}
          </Button>
          {(poNo || status) && (
            <Button asChild variant="outline" size="sm">
              <Link href="/invoices">{t("clear", lang)}</Link>
            </Button>
          )}
        </div>
      </form>

      {invoicesPage === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : (
        <>
          <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
            <table className="w-full min-w-[48rem] text-sm">
              <thead className="bg-slate-100 text-left text-slate-600">
                <tr>
                  <th className="px-4 py-2">{t("invoiceNo", lang)}</th>
                  <th className="px-4 py-2">{t("supplierCode", lang)}</th>
                  <th className="px-4 py-2">{t("poNo", lang)}</th>
                  <th className="px-4 py-2">{t("invoiceDate", lang)}</th>
                  <th className="px-4 py-2 text-right">{t("totalAmount", lang)}</th>
                  <th className="px-4 py-2">{t("status", lang)}</th>
                </tr>
              </thead>
              <tbody>
                {invoicesPage.content.length === 0 && (
                  <tr>
                    <td colSpan={6} className="px-4 py-6 text-slate-500">
                      {t("noInvoices", lang)}
                    </td>
                  </tr>
                )}
                {invoicesPage.content.map((inv) => (
                  <tr key={inv.id} className="border-t border-slate-100 hover:bg-slate-50">
                    <td className="px-4 py-2 font-mono">
                      <Link href={`/invoices/${inv.id}`} className="text-blue-700 hover:underline">
                        {inv.invoiceNo}
                      </Link>
                    </td>
                    <td className="px-4 py-2 font-mono">{inv.supplierCode}</td>
                    <td className="px-4 py-2 font-mono">
                      <Link
                        href={`/purchasing/orders/${encodeURIComponent(inv.poNo)}`}
                        className="text-blue-700 hover:underline"
                      >
                        {inv.poNo}
                      </Link>
                    </td>
                    <td className="px-4 py-2">{inv.invoiceDate}</td>
                    <td className="px-4 py-2 text-right font-mono">
                      {inv.totalAmount.toLocaleString("en-US")} {inv.currency}
                    </td>
                    <td className="px-4 py-2">
                      <InvoiceStatusBadge status={inv.status} lang={lang} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {invoicesPage.totalPages > 1 && (
            <div className="flex items-center justify-between text-sm text-slate-600">
              <span>
                {t("pageOf", lang)} {invoicesPage.page + 1} / {invoicesPage.totalPages}
              </span>
              <div className="flex gap-2">
                {invoicesPage.page > 0 && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(poNo, status, invoicesPage.page - 1)}>{t("previous", lang)}</Link>
                  </Button>
                )}
                {invoicesPage.page + 1 < invoicesPage.totalPages && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(poNo, status, invoicesPage.page + 1)}>{t("next", lang)}</Link>
                  </Button>
                )}
              </div>
            </div>
          )}
        </>
      )}
    </section>
  );
}
