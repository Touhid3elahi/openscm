import Link from "next/link";
import { Button } from "@/components/ui/button";
import type { EdiMessage, EdiMessageStatus } from "@/lib/api";
import { t, type Key, type Lang } from "@/lib/i18n";

const STATUS_LABEL: Record<EdiMessageStatus, Key> = {
  GENERATED: "ediStatusGenerated",
  SENT: "ediStatusSent",
  FAILED: "ediStatusFailed",
  RECEIVED: "ediStatusReceived",
  PROCESSED: "ediStatusProcessed",
};

/** Table of stored EDI messages with a raw-download link per row. */
export function EdiMessageTable({
  messages,
  lang,
  showPoNo,
}: {
  messages: EdiMessage[];
  lang: Lang;
  showPoNo: boolean;
}) {
  return (
    <div className="overflow-x-auto rounded border border-slate-200">
      <table className="w-full min-w-[44rem] text-sm">
        <thead className="bg-slate-100 text-left text-slate-600">
          <tr>
            <th className="px-4 py-2">{t("transactionSet", lang)}</th>
            <th className="px-4 py-2">{t("direction", lang)}</th>
            {showPoNo && <th className="px-4 py-2">{t("poNo", lang)}</th>}
            <th className="px-4 py-2">{t("shipmentOrInvoiceNo", lang)}</th>
            <th className="px-4 py-2">{t("controlNumber", lang)}</th>
            <th className="px-4 py-2">{t("status", lang)}</th>
            <th className="px-4 py-2">{t("createdAt", lang)}</th>
            <th className="px-4 py-2">{t("download", lang)}</th>
          </tr>
        </thead>
        <tbody>
          {messages.map((m) => (
            <tr key={m.id} className="border-t border-slate-100">
              <td className="px-4 py-2 font-mono">{m.transactionSet}</td>
              <td className="px-4 py-2">{t(m.direction === "IN" ? "directionIn" : "directionOut", lang)}</td>
              {showPoNo && (
                <td className="px-4 py-2 font-mono">
                  {m.poNo ? (
                    <Link
                      href={`/purchasing/orders/${encodeURIComponent(m.poNo)}`}
                      className="text-blue-700 hover:underline"
                    >
                      {m.poNo}
                    </Link>
                  ) : (
                    "-"
                  )}
                </td>
              )}
              <td className="px-4 py-2 font-mono">{m.shipmentId ?? m.invoiceNo ?? "-"}</td>
              <td className="px-4 py-2 font-mono">{m.controlNumber ?? "-"}</td>
              <td className="px-4 py-2">{t(STATUS_LABEL[m.status], lang)}</td>
              <td className="px-4 py-2">{m.createdAt.replace("T", " ")}</td>
              <td className="px-4 py-2">
                <div className="flex gap-2">
                  <Button asChild variant="outline" size="sm">
                    <Link href={`/edi/messages/${m.id}`}>{t("details", lang)}</Link>
                  </Button>
                  <Button asChild variant="outline" size="sm">
                    <a href={`/api/edi/messages/${m.id}/raw`} download>
                      {t("download", lang)}
                    </a>
                  </Button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
