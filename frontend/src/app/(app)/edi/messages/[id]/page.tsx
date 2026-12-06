import Link from "next/link";
import { Button } from "@/components/ui/button";
import {
  fetchEdiMessageDetail,
  fetchExpectedReceipts,
  type AckCode,
  type EdiMessageStatus,
  type ExpectedReceipt,
} from "@/lib/api";
import { getLang, t, type Key } from "@/lib/i18n";

export const dynamic = "force-dynamic";

const STATUS_LABEL: Record<EdiMessageStatus, Key> = {
  GENERATED: "ediStatusGenerated",
  SENT: "ediStatusSent",
  FAILED: "ediStatusFailed",
  RECEIVED: "ediStatusReceived",
  PROCESSED: "ediStatusProcessed",
};

const ACK_CODE_LABEL: Record<AckCode, Key> = {
  A: "ack997CodeA",
  E: "ack997CodeE",
  R: "ack997CodeR",
};

export default async function EdiMessageDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const [detail, lang] = await Promise.all([fetchEdiMessageDetail(id), getLang()]);

  if (detail === null) {
    return (
      <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
        {t("backendDown", lang)}
      </p>
    );
  }
  if (detail === "not_found") {
    return (
      <section className="space-y-3">
        <p className="rounded border border-slate-200 bg-white p-4 text-sm text-slate-600">
          {t("ediMessageNotFound", lang)}
        </p>
        <Button asChild variant="outline" size="sm">
          <Link href="/edi/messages">{t("backToList", lang)}</Link>
        </Button>
      </section>
    );
  }

  const { message, errors, parsed, parsedInvoice, acknowledgment } = detail;
  const isAsn = message.direction === "IN" && message.transactionSet === "856";
  const isInvoice = message.direction === "IN" && message.transactionSet === "810";
  let expected: ExpectedReceipt | null = null;
  if (isAsn && message.status === "PROCESSED" && message.poNo) {
    const receipts = await fetchExpectedReceipts({ poNo: message.poNo });
    expected = receipts?.find((r) => r.ediMessageId === message.id) ?? null;
  }

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("edi", lang)} / {t("ediMessageDetail", lang)} #{message.id}
      </h1>

      <div className="grid grid-cols-2 gap-3 rounded-lg border border-slate-200 bg-white p-5 text-sm sm:grid-cols-4">
        <Field label={t("transactionSet", lang)} value={message.transactionSet} />
        <Field label={t("direction", lang)} value={t(message.direction === "IN" ? "directionIn" : "directionOut", lang)} />
        <Field label={t("status", lang)} value={t(STATUS_LABEL[message.status], lang)} />
        <Field label={t("controlNumber", lang)} value={message.controlNumber ?? "-"} mono />
        <Field label={t("poNo", lang)} value={message.poNo ?? "-"} mono />
        {isInvoice ? (
          <>
            <Field label={t("invoiceNo", lang)} value={message.invoiceNo ?? "-"} mono />
            <Field label={t("supplierCode", lang)} value={message.supplierCode ?? "-"} mono />
          </>
        ) : (
          <Field label={t("shipmentId", lang)} value={message.shipmentId ?? "-"} mono />
        )}
        <Field label={t("createdAt", lang)} value={message.createdAt.replace("T", " ")} />
        <div>
          <Button asChild variant="outline" size="sm">
            <a href={`/api/edi/messages/${message.id}/raw`} download>
              {t("download", lang)}
            </a>
          </Button>
        </div>
      </div>

      {errors.length > 0 && (
        <div role="alert" className="space-y-2 rounded-lg border border-red-200 bg-red-50 p-5 text-sm text-red-700">
          <h2 className="font-semibold">{t("errorList", lang)}</h2>
          <ul className="list-disc pl-5">
            {errors.map((e, i) => (
              <li key={i}>{e}</li>
            ))}
          </ul>
        </div>
      )}

      {isAsn && (
        <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-800">{t("parsedView", lang)}</h2>
          {parsed === null || parsed.lines.length === 0 ? (
            <p className="text-sm text-slate-500">{t("noParsedData", lang)}</p>
          ) : (
            <div className="overflow-x-auto rounded border border-slate-200">
              <table className="w-full min-w-[28rem] text-sm">
                <thead className="bg-slate-100 text-left text-slate-600">
                  <tr>
                    <th className="px-3 py-2">{t("asnLine", lang)}</th>
                    <th className="px-3 py-2">{t("lineNo", lang)}</th>
                    <th className="px-3 py-2">{t("item", lang)}</th>
                    <th className="px-3 py-2 text-right">{t("shippedQty", lang)}</th>
                  </tr>
                </thead>
                <tbody>
                  {parsed.lines.map((l) => (
                    <tr key={l.position} className="border-t border-slate-100">
                      <td className="px-3 py-2">{l.position}</td>
                      <td className="px-3 py-2">{l.poLineNo ?? "-"}</td>
                      <td className="px-3 py-2 font-mono">{l.itemCode ?? "-"}</td>
                      <td className="px-3 py-2 text-right font-mono">{l.shippedQty}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {parsed?.shipDate && (
            <p className="text-sm text-slate-600">
              {t("shipDate", lang)}: {parsed.shipDate}
            </p>
          )}
        </div>
      )}

      {isInvoice && (
        <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-800">{t("parsedView", lang)}</h2>
          {parsedInvoice === null || parsedInvoice.lines.length === 0 ? (
            <p className="text-sm text-slate-500">{t("noParsedData", lang)}</p>
          ) : (
            <>
              <div className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
                <Field label={t("invoiceNo", lang)} value={parsedInvoice.invoiceNo ?? "-"} mono />
                <Field label={t("invoiceDate", lang)} value={parsedInvoice.invoiceDate ?? "-"} />
                <Field label={t("poNo", lang)} value={parsedInvoice.poNo ?? "-"} mono />
                <Field
                  label={t("totalAmount", lang)}
                  value={
                    parsedInvoice.totalAmount === null
                      ? "-"
                      : `${parsedInvoice.totalAmount.toLocaleString("en-US")} ${
                          parsedInvoice.currency ?? t("currencyFromPo", lang)
                        }`
                  }
                  mono
                />
              </div>
              <div className="overflow-x-auto rounded border border-slate-200">
                <table className="w-full min-w-[36rem] text-sm">
                  <thead className="bg-slate-100 text-left text-slate-600">
                    <tr>
                      <th className="px-3 py-2">{t("invoiceLine", lang)}</th>
                      <th className="px-3 py-2">{t("lineNo", lang)}</th>
                      <th className="px-3 py-2">{t("buyerPart", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("quantity", lang)}</th>
                      <th className="px-3 py-2">{t("unitOfMeasure", lang)}</th>
                      <th className="px-3 py-2 text-right">{t("unitPrice", lang)}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {parsedInvoice.lines.map((l) => (
                      <tr key={l.position} className="border-t border-slate-100">
                        <td className="px-3 py-2">{l.position}</td>
                        <td className="px-3 py-2">{l.poLineNo}</td>
                        <td className="px-3 py-2 font-mono">{l.buyerPart ?? "-"}</td>
                        <td className="px-3 py-2 text-right font-mono">{l.quantity}</td>
                        <td className="px-3 py-2">{l.unitOfMeasure}</td>
                        <td className="px-3 py-2 text-right font-mono">{l.unitPrice}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
          {message.invoiceId !== null && (
            <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
              <Link href={`/invoices/${message.invoiceId}`}>
                {t("createdInvoice", lang)} #{message.invoiceId}
              </Link>
            </Button>
          )}
        </div>
      )}

      {message.direction === "IN" && (
        <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-800">{t("functionalAck997", lang)}</h2>
          {acknowledgment === null ? (
            <p className="text-sm text-slate-500">{t("ack997Pending", lang)}</p>
          ) : (
            <div className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
              <Field
                label={t("ack997Code", lang)}
                value={acknowledgment.code ? t(ACK_CODE_LABEL[acknowledgment.code], lang) : "-"}
              />
              <Field label={t("controlNumber", lang)} value={acknowledgment.controlNumber} mono />
              <Field label={t("createdAt", lang)} value={acknowledgment.createdAt.replace("T", " ")} />
              <div className="flex flex-wrap gap-2">
                <Button asChild variant="outline" size="sm">
                  <Link href={`/edi/messages/${acknowledgment.id}`}>{t("ack997Open", lang)}</Link>
                </Button>
                <Button asChild variant="outline" size="sm">
                  <a href={`/api/edi/messages/${acknowledgment.id}/raw`} download>
                    {t("ack997Download", lang)}
                  </a>
                </Button>
              </div>
            </div>
          )}
        </div>
      )}

      {message.relatedMessageId !== null && (
        <p className="text-sm text-slate-600">
          {t("ack997Acknowledges", lang)}:{" "}
          <Link className="text-blue-800 underline" href={`/edi/messages/${message.relatedMessageId}`}>
            #{message.relatedMessageId}
          </Link>
        </p>
      )}

      {isInvoice && message.status === "RECEIVED" && (
        <p className="rounded border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
          {t("invoicePending", lang)}
        </p>
      )}

      {isAsn && message.status === "RECEIVED" && (
        <p className="rounded border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
          {t("asnPending", lang)}
        </p>
      )}

      {expected && (
        <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="text-base font-semibold text-slate-800">
            {t("expectedReceipt", lang)} - {expected.shipmentId} (
            {t(expected.status === "EXPECTED" ? "expectedStatusExpected" : "expectedStatusConfirmed", lang)})
          </h2>
          <div className="overflow-x-auto rounded border border-slate-200">
            <table className="w-full min-w-[36rem] text-sm">
              <thead className="bg-slate-100 text-left text-slate-600">
                <tr>
                  <th className="px-3 py-2">{t("lineNo", lang)}</th>
                  <th className="px-3 py-2">{t("item", lang)}</th>
                  <th className="px-3 py-2 text-right">{t("shippedQty", lang)}</th>
                  <th className="px-3 py-2">{t("status", lang)}</th>
                  <th className="px-3 py-2">{t("exceptionCode", lang)}</th>
                </tr>
              </thead>
              <tbody>
                {expected.lines.map((l) => (
                  <tr key={l.id} className="border-t border-slate-100">
                    <td className="px-3 py-2">{l.poLineNo ?? "-"}</td>
                    <td className="px-3 py-2 font-mono">{l.itemCode ?? "-"}</td>
                    <td className="px-3 py-2 text-right font-mono">{l.shippedQty}</td>
                    <td className="px-3 py-2">
                      {t(l.status === "OK" ? "lineStatusOk" : "lineStatusException", lang)}
                    </td>
                    <td className="px-3 py-2 text-xs text-red-700">
                      {l.exceptionCode ? `${l.exceptionCode}: ${l.exceptionDetail ?? ""}` : ""}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {expected.status === "EXPECTED" && (
            <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
              <Link
                href={`/receiving/receipts/new?poNo=${encodeURIComponent(expected.poNo)}&expectedReceiptId=${expected.id}`}
              >
                {t("receiveFromAsn", lang)}
              </Link>
            </Button>
          )}
        </div>
      )}

      <Button asChild variant="outline" size="sm">
        <Link href="/edi/messages">{t("backToList", lang)}</Link>
      </Button>
    </section>
  );
}

function Field({ label, value, mono }: { label: string; value: string; mono?: boolean }) {
  return (
    <div>
      <div className="text-xs font-medium text-slate-500">{label}</div>
      <div className={mono ? "font-mono" : undefined}>{value}</div>
    </div>
  );
}
