import Link from "next/link";
import { GoodsReceiptForm } from "@/components/receiving/GoodsReceiptForm";
import { Button } from "@/components/ui/button";
import { fetchExpectedReceipt, fetchExpectedReceipts, fetchReceiptProgress } from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

export default async function NewGoodsReceiptPage({
  searchParams,
}: {
  searchParams: Promise<{ poNo?: string; expectedReceiptId?: string }>;
}) {
  const { poNo, expectedReceiptId } = await searchParams;
  const [progress, lang, demoUser] = await Promise.all([
    poNo?.trim() ? fetchReceiptProgress(poNo.trim()) : Promise.resolve("not_found" as const),
    getLang(),
    getDemoUser(),
  ]);

  // The expected receipt is created asynchronously from an ASN; if it is missing or unusable the form simply
  // starts empty (with a notice) and nothing is linked.
  const expectedId = expectedReceiptId?.trim() ?? "";
  const expectedResult = /^\d+$/.test(expectedId) ? await fetchExpectedReceipt(expectedId) : null;
  const expected =
    expectedResult && expectedResult !== "not_found" && expectedResult.status === "EXPECTED"
    && expectedResult.poNo === poNo?.trim()
      ? expectedResult
      : null;
  const expectedUnusable = expectedId !== "" && expected === null;
  const openAsns =
    expected === null && poNo?.trim()
      ? ((await fetchExpectedReceipts({ poNo: poNo.trim(), status: "EXPECTED" })) ?? [])
      : [];
  const prefill: Record<number, string> = {};
  for (const line of expected?.lines ?? []) {
    if (line.status === "OK" && line.poLineNo !== null) {
      prefill[line.poLineNo] = String(line.shippedQty);
    }
  }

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
        <>
        {expectedUnusable && (
          <p role="alert" className="rounded border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
            {t("asnNotUsable", lang)}
          </p>
        )}
        {openAsns.length > 0 && (
          <div className="rounded border border-slate-200 bg-white p-4 text-sm">
            <span className="font-medium text-slate-700">{t("openAsns", lang)}: </span>
            {openAsns.map((a) => (
              <Link
                key={a.id}
                href={`/receiving/receipts/new?poNo=${encodeURIComponent(a.poNo)}&expectedReceiptId=${a.id}`}
                className="mr-3 font-mono text-blue-700 hover:underline"
              >
                {a.shipmentId}
                <span className="ml-1 font-sans text-xs text-slate-500">
                  ({t(a.source === "PORTAL" ? "sourcePortal" : "sourceEdi", lang)})
                </span>
              </Link>
            ))}
          </div>
        )}
        <GoodsReceiptForm
          progress={progress}
          demoUser={demoUser}
          expectedReceiptId={expected?.id ?? null}
          initialQuantities={prefill}
          asnBanner={
            expected
              ? {
                  title: `${t(expected.source === "PORTAL" ? "fromPortalShipment" : "fromAsn", lang)} ${expected.shipmentId}`,
                  hint: t("fromAsnPrefilled", lang),
                  skipped: expected.lines.some((l) => l.status === "EXCEPTION")
                    ? `${t("asnLinesSkipped", lang)} ${expected.lines
                        .filter((l) => l.status === "EXCEPTION")
                        .map((l) => `${l.poLineNo ?? l.itemCode ?? l.asnLineNo}: ${l.exceptionCode ?? ""}`)
                        .join(", ")}`
                    : null,
                }
              : null
          }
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
        </>
      )}
    </section>
  );
}
