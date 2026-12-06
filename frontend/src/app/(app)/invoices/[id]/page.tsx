import Link from "next/link";
import { AuditHistorySection } from "@/components/purchasing/AuditHistorySection";
import { InvoiceActions } from "@/components/invoice/InvoiceActions";
import { InvoiceStatusBadge } from "@/components/invoice/InvoiceStatusBadge";
import { Button } from "@/components/ui/button";
import { fetchAuditLogs, fetchInvoice, type MatchReason } from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t, type Key } from "@/lib/i18n";

export const dynamic = "force-dynamic";

const REASON_LABELS: Record<MatchReason, Key> = {
  QTY_EXCEEDS_RECEIVED: "reasonQtyExceedsReceived",
  PRICE_VARIANCE: "reasonPriceVariance",
  SUPPLIER_MISMATCH: "reasonSupplierMismatch",
  CURRENCY_MISMATCH: "reasonCurrencyMismatch",
};

export default async function InvoiceDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const [invoice, auditPage, lang, demoUser] = await Promise.all([
    fetchInvoice(id),
    fetchAuditLogs({ entityType: "INVOICE", entityKey: id, size: 50 }),
    getLang(),
    getDemoUser(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("invoice", lang)} / {t("invoices", lang)}
      </h1>

      {invoice === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : invoice === "not_found" ? (
        <div className="space-y-3 rounded border border-slate-200 bg-white p-5">
          <p className="text-sm text-slate-600">{t("noInvoices", lang)}</p>
          <Button asChild variant="outline" size="sm">
            <Link href="/invoices">{t("backToList", lang)}</Link>
          </Button>
        </div>
      ) : (
        <>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <span className="font-mono text-lg font-semibold text-slate-800">{invoice.invoiceNo}</span>
              <InvoiceStatusBadge status={invoice.status} lang={lang} />
            </div>
            <Button asChild variant="outline" size="sm">
              <Link href="/invoices">{t("backToList", lang)}</Link>
            </Button>
          </div>

          <InvoiceActions
            invoiceId={invoice.id}
            status={invoice.status}
            version={invoice.version}
            demoUser={demoUser}
            labels={{
              rematch: t("rematch", lang),
              approvePayment: t("approvePayment", lang),
              releaseHold: t("releaseHold", lang),
              reject: t("reject", lang),
              comment: t("comment", lang),
              cancel: t("cancel", lang),
              commentRequiredForRelease: t("commentRequiredForRelease", lang),
              commentRequiredForReject: t("commentRequiredForInvoiceReject", lang),
              rematchedInvoice: t("rematchedInvoice", lang),
              paymentApprovedInvoice: t("paymentApprovedInvoice", lang),
              holdReleasedInvoice: t("holdReleasedInvoice", lang),
              invoiceRejected: t("invoiceRejectedNotice", lang),
            }}
          />

          {invoice.status === "ON_HOLD" && invoice.createdBy === demoUser && (
            <p className="rounded border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
              {t("selfReleaseHint", lang)}
            </p>
          )}

          <dl className="grid grid-cols-1 gap-4 rounded-lg border border-slate-200 bg-white p-5 text-sm sm:grid-cols-3">
            <div>
              <dt className="text-xs font-medium text-slate-500">{t("poNo", lang)}</dt>
              <dd className="font-mono">
                <Link
                  href={`/purchasing/orders/${encodeURIComponent(invoice.poNo)}`}
                  className="text-blue-700 hover:underline"
                >
                  {invoice.poNo}
                </Link>
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">{t("supplierCode", lang)}</dt>
              <dd className="font-mono">{invoice.supplierCode}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">{t("invoiceDate", lang)}</dt>
              <dd>{invoice.invoiceDate}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">{t("totalAmount", lang)}</dt>
              <dd className="font-mono">
                {invoice.totalAmount.toLocaleString("en-US")} {invoice.currency}
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">{t("createdBy", lang)}</dt>
              <dd className="font-mono text-xs">{invoice.createdBy}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">{t("invoiceSource", lang)}</dt>
              <dd>
                {invoice.source === "EDI" ? t("invoiceSourceEdi", lang) : t("invoiceSourceManual", lang)}
                {invoice.source === "EDI" && invoice.ediMessageId !== null && (
                  <>
                    {" "}
                    <Link href={`/edi/messages/${invoice.ediMessageId}`} className="text-blue-700 hover:underline">
                      {t("viewEdiMessage", lang)} #{invoice.ediMessageId}
                    </Link>
                  </>
                )}
              </dd>
            </div>
            {invoice.approvedBy && (
              <div>
                <dt className="text-xs font-medium text-slate-500">{t("approvedBy", lang)}</dt>
                <dd className="font-mono text-xs">{invoice.approvedBy}</dd>
              </div>
            )}
            {invoice.releaseComment && (
              <div className="sm:col-span-3">
                <dt className="text-xs font-medium text-slate-500">{t("releaseComment", lang)}</dt>
                <dd>{invoice.releaseComment}</dd>
              </div>
            )}
            {invoice.rejectedBy && (
              <div>
                <dt className="text-xs font-medium text-slate-500">{t("rejectedBy", lang)}</dt>
                <dd className="font-mono text-xs">{invoice.rejectedBy}</dd>
              </div>
            )}
            {invoice.rejectComment && (
              <div className="sm:col-span-3">
                <dt className="text-xs font-medium text-slate-500">{t("rejectionReason", lang)}</dt>
                <dd>{invoice.rejectComment}</dd>
              </div>
            )}
          </dl>

          <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-800">{t("matchResult", lang)}</h2>
            {invoice.match === null ? (
              <p className="text-sm text-slate-500">{t("noMatchResult", lang)}</p>
            ) : (
              <div className="overflow-x-auto rounded border border-slate-200">
                <table className="w-full min-w-[56rem] text-sm">
                  <thead className="bg-slate-100 text-left text-slate-600">
                    <tr>
                      <th className="w-12 px-3 py-2">{t("lineNo", lang)}</th>
                      <th className="px-3 py-2">{t("item", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("orderedQty", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("receivedQty", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("invoicedQty", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("poUnitPrice", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("invoiceUnitPrice", lang)}</th>
                      <th className="px-3 py-2">{t("matchLineResult", lang)}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {invoice.match.lines.map((line) => (
                      <tr key={line.poLineNo} className="border-t border-slate-100 align-top">
                        <td className="px-3 py-2">{line.poLineNo}</td>
                        <td className="px-3 py-2 font-mono">{line.itemCode}</td>
                        <td className="px-3 py-2 text-right font-mono">{line.orderedQty}</td>
                        <td className="px-3 py-2 text-right font-mono">{line.receivedQty}</td>
                        <td className="px-3 py-2 text-right font-mono">{line.invoicedQty}</td>
                        <td className="px-3 py-2 text-right font-mono">{line.poUnitPrice}</td>
                        <td className="px-3 py-2 text-right font-mono">{line.invoiceUnitPrice}</td>
                        <td className="px-3 py-2">
                          {line.reasons.length === 0 ? (
                            <span className="rounded bg-green-100 px-2 py-0.5 text-xs font-medium text-green-800">
                              {t("matchResultOk", lang)}
                            </span>
                          ) : (
                            <ul className="space-y-1">
                              {line.reasons.map((reason) => (
                                <li key={reason}>
                                  <span className="rounded bg-red-100 px-2 py-0.5 text-xs font-medium text-red-800">
                                    {t(REASON_LABELS[reason], lang)}
                                  </span>
                                </li>
                              ))}
                            </ul>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          <AuditHistorySection logs={auditPage ? auditPage.content : null} lang={lang} />
        </>
      )}
    </section>
  );
}
