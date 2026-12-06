import Link from "next/link";
import { ShipmentForm } from "@/components/shipping/ShipmentForm";
import { Button } from "@/components/ui/button";
import { fetchPurchaseOrders, fetchShippableOrder, type PurchaseOrder } from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

export default async function NewShipmentPage({ searchParams }: { searchParams: Promise<{ poNo?: string }> }) {
  const { poNo: rawPoNo } = await searchParams;
  const poNo = rawPoNo?.trim() ?? "";
  const [lang, demoUser] = await Promise.all([getLang(), getDemoUser()]);

  // Without a PO: pick one of the orders that can be shipped (the backend scopes the list for supplier users).
  if (!poNo) {
    const [approved, partial] = await Promise.all([
      fetchPurchaseOrders({ status: "APPROVED", size: 100 }),
      fetchPurchaseOrders({ status: "PARTIALLY_RECEIVED", size: 100 }),
    ]);
    const orders: PurchaseOrder[] | null =
      approved && partial ? [...approved.content, ...partial.content].sort((a, b) => b.id - a.id) : null;
    return (
      <section className="space-y-4">
        <h1 className="text-xl font-bold">{t("shipping", lang)} / {t("newShipment", lang)}</h1>
        {orders === null ? (
          <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">{t("backendDown", lang)}</p>
        ) : (
          <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
            <p className="text-sm text-slate-600">{t("selectOrderToShip", lang)}</p>
            {orders.length === 0 ? (
              <p className="text-sm text-slate-500">{t("noShippableOrders", lang)}</p>
            ) : (
              <ul className="divide-y divide-slate-100 text-sm">
                {orders.map((o) => (
                  <li key={o.poNo} className="flex flex-wrap items-center gap-4 py-2">
                    <Link href={`/shipping/shipments/new?poNo=${encodeURIComponent(o.poNo)}`}
                      className="font-mono text-blue-700 hover:underline">{o.poNo}</Link>
                    <span className="font-mono text-slate-600">{o.supplierCode}</span>
                    <span className="font-mono text-slate-600">{o.plantCode}</span>
                    <span className="text-slate-500">{o.requestedDeliveryDate ?? ""}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
      </section>
    );
  }

  const order = await fetchShippableOrder(poNo);
  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">{t("shipping", lang)} / {t("newShipment", lang)}</h1>
      {order === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">{t("backendDown", lang)}</p>
      ) : order === "not_found" ? (
        <div className="space-y-3 rounded border border-slate-200 bg-white p-5">
          <p className="text-sm text-slate-600">{t("poNotFound", lang)}</p>
          <Button asChild variant="outline" size="sm"><Link href="/shipping/shipments/new">{t("backToList", lang)}</Link></Button>
        </div>
      ) : !order.shippable ? (
        <div className="space-y-3 rounded border border-amber-200 bg-amber-50 p-5">
          <p className="text-sm text-amber-800">{t("orderNotShippable", lang)}</p>
          <Button asChild variant="outline" size="sm"><Link href="/shipping/shipments/new">{t("backToList", lang)}</Link></Button>
        </div>
      ) : (
        <ShipmentForm
          order={order}
          demoUser={demoUser}
          labels={{
            poNo: t("poNo", lang),
            shipToPlant: t("shipToPlant", lang),
            shipDate: t("shipDate", lang),
            carrier: t("carrier", lang),
            trackingNo: t("trackingNo", lang),
            eta: t("eta", lang),
            lineNo: t("lineNo", lang),
            item: t("item", lang),
            orderedQty: t("orderedQty", lang),
            receivedQty: t("receivedQty", lang),
            inTransitQty: t("inTransitQty", lang),
            shippableQty: t("shippableQty", lang),
            packedTotal: t("packedTotal", lang),
            packages: t("packages", lang),
            packageType: t("packageType", lang),
            packageSingle: t("packageSingle", lang),
            packageMixed: t("packageMixed", lang),
            packageMaster: t("packageMaster", lang),
            parentPackage: t("parentPackage", lang),
            noParent: t("noParent", lang),
            addPackage: t("addPackage", lang),
            removePackage: t("removePackage", lang),
            packQty: t("packQty", lang),
            packingRulesHint: t("packingRulesHint", lang),
            saveShipmentDraft: t("saveShipmentDraft", lang),
            saving: t("saving", lang),
            cancel: t("cancel", lang),
            shipmentNeedsPackage: t("shipmentNeedsPackage", lang),
            shipmentQtyExceeds: t("shipmentQtyExceeds", lang),
          }}
        />
      )}
    </section>
  );
}
