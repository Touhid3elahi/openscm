import {
  PurchaseOrderForm,
  type PurchaseOrderFormLabels,
} from "@/components/purchasing/PurchaseOrderForm";
import { fetchItems, fetchPlants, fetchSuppliers } from "@/lib/api";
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

export default async function NewPurchaseOrderPage() {
  const [suppliers, plants, items, lang, demoUser] = await Promise.all([
    fetchSuppliers(),
    fetchPlants(),
    fetchItems(),
    getLang(),
    getDemoUser(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("purchasing", lang)} / {t("newPurchaseOrder", lang)}
      </h1>

      {suppliers === null || plants === null || items === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : (
        <PurchaseOrderForm
          suppliers={suppliers}
          plants={plants}
          items={items}
          labels={getFormLabels(lang)}
          lang={lang}
          demoUser={demoUser}
        />
      )}
    </section>
  );
}
