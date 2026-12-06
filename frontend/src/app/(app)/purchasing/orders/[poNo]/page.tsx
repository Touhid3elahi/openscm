import Link from "next/link";
import { AuditHistorySection } from "@/components/purchasing/AuditHistorySection";
import {
  PurchaseOrderForm,
  type PurchaseOrderFormLabels,
} from "@/components/purchasing/PurchaseOrderForm";
import { Button } from "@/components/ui/button";
import { GoodsReceiptSection } from "@/components/receiving/GoodsReceiptSection";
import { InvoiceSection } from "@/components/invoice/InvoiceSection";
import { EdiSection } from "@/components/edi/EdiSection";
import { ShipmentSection } from "@/components/shipping/ShipmentSection";
import {
  fetchAuditLogs,
  fetchEdiMessages,
  fetchGoodsReceipts,
  fetchInvoices,
  fetchItems,
  fetchPlants,
  fetchPurchaseOrder,
  fetchShipments,
  fetchSuppliers,
} from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t, type Lang } from "@/lib/i18n";

export const dynamic = "force-dynamic";

function getFormLabels(lang: Lang): PurchaseOrderFormLabels {
  return {
    backToList: t("backToList", lang),
    poNo: t("poNo", lang),
    status: t("status", lang),
    statusDraft: t("statusDraft", lang),
    statusSubmitted: t("statusSubmitted", lang),
    statusApproved: t("statusApproved", lang),
    statusRejected: t("statusRejected", lang),
    supplier: t("supplier", lang),
    plant: t("plant", lang),
    orderDate: t("orderDate", lang),
    requestedDeliveryDate: t("requestedDeliveryDate", lang),
    remarks: t("remarks", lang),
    currency: t("currency", lang),
    totalAmount: t("totalAmount", lang),
    lines: t("lines", lang),
    lineNo: t("lineNo", lang),
    item: t("item", lang),
    quantity: t("quantity", lang),
    unitPrice: t("unitPrice", lang),
    amount: t("amount", lang),
    deliveryDate: t("deliveryDate", lang),
    addLine: t("addLine", lang),
    removeLine: t("removeLine", lang),
    saveDraft: t("saveDraft", lang),
    submitOrder: t("submitOrder", lang),
    saving: t("saving", lang),
    savedDraft: t("savedDraft", lang),
    submittedOrder: t("submittedOrder", lang),
    selectOption: t("selectOption", lang),
    readOnlySubmitted: t("readOnlySubmitted", lang),
    approve: t("approve", lang),
    reject: t("reject", lang),
    reopen: t("reopen", lang),
    cancel: t("cancel", lang),
    approvedBy: t("approvedBy", lang),
    rejectionReason: t("rejectionReason", lang),
    comment: t("comment", lang),
    commentRequiredForReject: t("commentRequiredForReject", lang),
    approvedOrder: t("approvedOrder", lang),
    rejectedOrder: t("rejectedOrder", lang),
    reopenedOrder: t("reopenedOrder", lang),
    selfApprovalHint: t("selfApprovalHint", lang),
  };
}

export default async function PurchaseOrderDetailPage({
  params,
}: {
  params: Promise<{ poNo: string }>;
}) {
  const { poNo } = await params;
  const [order, auditPage, receiptsPage, invoicesPage, ediPage, shipmentsPage, suppliers, plants, items, lang, demoUser] = await Promise.all([
    fetchPurchaseOrder(poNo),
    fetchAuditLogs({ entityType: "PURCHASE_ORDER", entityKey: poNo, size: 50 }),
    fetchGoodsReceipts({ poNo, size: 50 }),
    fetchInvoices({ poNo, size: 50 }),
    fetchEdiMessages({ poNo, size: 50 }),
    fetchShipments({ poNo, size: 50 }),
    fetchSuppliers(),
    fetchPlants(),
    fetchItems(),
    getLang(),
    getDemoUser(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("purchasing", lang)} / {t("purchaseOrders", lang)}
      </h1>

      {order === null || suppliers === null || plants === null || items === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : order === "not_found" ? (
        <div className="space-y-3 rounded border border-slate-200 bg-white p-5">
          <p className="text-sm text-slate-600">{t("poNotFound", lang)}</p>
          <Button asChild variant="outline" size="sm">
            <Link href="/purchasing/orders">{t("backToList", lang)}</Link>
          </Button>
        </div>
      ) : (
        <>
          <PurchaseOrderForm
            suppliers={suppliers}
            plants={plants}
            items={items}
            initialOrder={order}
            labels={getFormLabels(lang)}
            lang={lang}
            demoUser={demoUser}
          />
          <ShipmentSection
            poNo={order.poNo}
            status={order.status}
            shipments={shipmentsPage ? shipmentsPage.content : null}
            lang={lang}
          />
          <GoodsReceiptSection
            poNo={order.poNo}
            status={order.status}
            receipts={receiptsPage ? receiptsPage.content : null}
            lang={lang}
          />
          <InvoiceSection
            poNo={order.poNo}
            status={order.status}
            invoices={invoicesPage ? invoicesPage.content : null}
            lang={lang}
          />
          <EdiSection messages={ediPage ? ediPage.content : null} lang={lang} />
          <AuditHistorySection logs={auditPage ? auditPage.content : null} lang={lang} />
        </>
      )}
    </section>
  );
}
