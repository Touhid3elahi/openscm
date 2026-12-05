import Link from "next/link";
import { Button } from "@/components/ui/button";
import type { GoodsReceipt, PurchaseOrderStatus } from "@/lib/api";
import { t, type Lang } from "@/lib/i18n";

export function GoodsReceiptSection({
  poNo,
  status,
  receipts,
  lang,
}: {
  poNo: string;
  status: PurchaseOrderStatus;
  receipts: GoodsReceipt[] | null;
  lang: Lang;
}) {
  const canReceive = status === "APPROVED" || status === "PARTIALLY_RECEIVED";
  const showSection = canReceive || status === "RECEIVED" || (receipts?.length ?? 0) > 0;
  if (!showSection) return null;

  return (
    <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-base font-semibold text-slate-800">{t("goodsReceiptsForOrder", lang)}</h2>
        {canReceive && (
          <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            <Link href={`/receiving/receipts/new?poNo=${encodeURIComponent(poNo)}`}>
              {t("newGoodsReceipt", lang)}
            </Link>
          </Button>
        )}
      </div>

      {receipts === null ? (
        <p role="alert" className="text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : receipts.length === 0 ? (
        <p className="text-sm text-slate-500">{t("noGoodsReceipts", lang)}</p>
      ) : (
        <div className="overflow-x-auto rounded border border-slate-200">
          <table className="w-full min-w-[32rem] text-sm">
            <thead className="bg-slate-100 text-left text-slate-600">
              <tr>
                <th className="px-4 py-2">{t("grNo", lang)}</th>
                <th className="px-4 py-2">{t("receivedDate", lang)}</th>
                <th className="px-4 py-2">{t("receivedBy", lang)}</th>
                <th className="px-4 py-2">{t("remarks", lang)}</th>
              </tr>
            </thead>
            <tbody>
              {receipts.map((gr) => (
                <tr key={gr.id} className="border-t border-slate-100">
                  <td className="px-4 py-2 font-mono">{gr.grNo}</td>
                  <td className="px-4 py-2">{gr.receivedDate}</td>
                  <td className="px-4 py-2 font-mono text-xs">{gr.receivedBy}</td>
                  <td className="px-4 py-2 text-slate-600">{gr.remarks ?? ""}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
