import Link from "next/link";
import { GoodsReceiptForm } from "@/components/receiving/GoodsReceiptForm";
import { Button } from "@/components/ui/button";
import { fetchReceiptProgress } from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

export default async function NewGoodsReceiptPage({
  searchParams,
}: {
  searchParams: Promise<{ poNo?: string }>;
}) {
  const { poNo } = await searchParams;
  const [progress, lang, demoUser] = await Promise.all([
    poNo?.trim() ? fetchReceiptProgress(poNo.trim()) : Promise.resolve("not_found" as const),
    getLang(),
    getDemoUser(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("receiving", lang)} / {t("newGoodsReceipt", lang)}
      </h1>

      {progress === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : progress === "not_found" ? (
        <div className="space-y-3 rounded border border-slate-200 bg-white p-5">
          <p className="text-sm text-slate-600">{t("poNotFound", lang)}</p>
          <Button asChild variant="outline" size="sm">
            <Link href="/purchasing/orders">{t("backToList", lang)}</Link>
          </Button>
        </div>
      ) : progress.status !== "APPROVED" && progress.status !== "PARTIALLY_RECEIVED" ? (
        <div className="space-y-3 rounded border border-amber-200 bg-amber-50 p-5">
          <p className="text-sm text-amber-800">{t("orderNotReceivable", lang)}</p>
          <Button asChild variant="outline" size="sm">
            <Link href={`/purchasing/orders/${encodeURIComponent(progress.poNo)}`}>
              {t("backToList", lang)}
            </Link>
          </Button>
        </div>
      ) : (
        <GoodsReceiptForm
          progress={progress}
          demoUser={demoUser}
          labels={{
            poNo: t("poNo", lang),
            receivedDate: t("receivedDate", lang),
            remarks: t("remarks", lang),
            lineNo: t("lineNo", lang),
            item: t("item", lang),
            orderedQty: t("orderedQty", lang),
            alreadyReceivedQty: t("alreadyReceivedQty", lang),
            remainingQty: t("remainingQty", lang),
            receiveQty: t("receiveQty", lang),
            postReceipt: t("postReceipt", lang),
            saving: t("saving", lang),
            cancel: t("cancel", lang),
            receiptEnterQty: t("receiptEnterQty", lang),
            receiptQtyExceeds: t("receiptQtyExceeds", lang),
          }}
        />
      )}
    </section>
  );
}
