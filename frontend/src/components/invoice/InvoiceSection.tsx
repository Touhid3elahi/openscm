import Link from "next/link";
import { InvoiceStatusBadge } from "@/components/invoice/InvoiceStatusBadge";
import { Button } from "@/components/ui/button";
import type { Invoice, PurchaseOrderStatus } from "@/lib/api";
import { t, type Lang } from "@/lib/i18n";

export function InvoiceSection({
  poNo,
  status,
  invoices,
  lang,
}: {
  poNo: string;
  status: PurchaseOrderStatus;
  invoices: Invoice[] | null;
  lang: Lang;
}) {
  const canInvoice = status === "PARTIALLY_RECEIVED" || status === "RECEIVED";
  if (!canInvoice && (invoices?.length ?? 0) === 0) return null;

  return (
    <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-base font-semibold text-slate-800">{t("invoicesForOrder", lang)}</h2>
        {canInvoice && (
          <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            <Link href={`/invoices/new?poNo=${encodeURIComponent(poNo)}`}>{t("newInvoice", lang)}</Link>
          </Button>
        )}
      </div>

      {invoices === null ? (
        <p role="alert" className="text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : invoices.length === 0 ? (
        <p className="text-sm text-slate-500">{t("noInvoices", lang)}</p>
      ) : (
        <div className="overflow-x-auto rounded border border-slate-200">
          <table className="w-full min-w-[32rem] text-sm">
            <thead className="bg-slate-100 text-left text-slate-600">
              <tr>
                <th className="px-4 py-2">{t("invoiceNo", lang)}</th>
                <th className="px-4 py-2">{t("invoiceDate", lang)}</th>
                <th className="px-4 py-2 text-right">{t("totalAmount", lang)}</th>
                <th className="px-4 py-2">{t("status", lang)}</th>
              </tr>
            </thead>
            <tbody>
              {invoices.map((inv) => (
                <tr key={inv.id} className="border-t border-slate-100">
                  <td className="px-4 py-2 font-mono">
                    <Link href={`/invoices/${inv.id}`} className="text-blue-700 hover:underline">
                      {inv.invoiceNo}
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
      )}
    </div>
  );
}
