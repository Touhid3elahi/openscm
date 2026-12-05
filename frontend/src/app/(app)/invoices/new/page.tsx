import Link from "next/link";
import { InvoiceForm } from "@/components/invoice/InvoiceForm";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { fetchBillingProgress } from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

export default async function NewInvoicePage({
  searchParams,
}: {
  searchParams: Promise<{ poNo?: string }>;
}) {
  const { poNo: rawPoNo } = await searchParams;
  const poNo = rawPoNo?.trim() ?? "";
  const [billing, lang, demoUser] = await Promise.all([
    poNo ? fetchBillingProgress(poNo) : Promise.resolve(undefined),
    getLang(),
    getDemoUser(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("invoice", lang)} / {t("newInvoice", lang)}
      </h1>

      <form
        method="GET"
        className="flex flex-wrap items-end gap-3 rounded-lg border border-slate-200 bg-white p-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="poNo" className="text-xs font-medium text-slate-600">
            {t("selectPurchaseOrder", lang)}
          </label>
          <Input id="poNo" name="poNo" defaultValue={poNo} className="w-56 bg-white font-mono" />
        </div>
        <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
          {t("loadOrder", lang)}
        </Button>
        <p className="text-xs text-slate-500">{t("selectPoHint", lang)}</p>
      </form>

      {billing === undefined ? null : billing === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : billing === "not_found" ? (
        <div className="space-y-3 rounded border border-slate-200 bg-white p-5">
          <p className="text-sm text-slate-600">{t("poNotFound", lang)}</p>
          <Button asChild variant="outline" size="sm">
            <Link href="/purchasing/orders">{t("backToList", lang)}</Link>
          </Button>
        </div>
      ) : billing.status !== "PARTIALLY_RECEIVED" && billing.status !== "RECEIVED" ? (
        <p className="rounded border border-amber-200 bg-amber-50 p-5 text-sm text-amber-800">
          {t("orderNotInvoiceable", lang)}
        </p>
      ) : (
        <InvoiceForm
          key={billing.poNo}
          billing={billing}
          demoUser={demoUser}
          labels={{
            invoiceNo: t("invoiceNo", lang),
            invoiceDate: t("invoiceDate", lang),
            poNo: t("poNo", lang),
            supplierCode: t("supplierCode", lang),
            currency: t("currency", lang),
            lineNo: t("lineNo", lang),
            item: t("item", lang),
            orderedQty: t("orderedQty", lang),
            receivedQty: t("receivedQty", lang),
            invoicedQty: t("invoicedQty", lang),
            billableQty: t("billableQty", lang),
            poUnitPrice: t("poUnitPrice", lang),
            invoiceQty: t("invoiceQty", lang),
            invoiceUnitPrice: t("invoiceUnitPrice", lang),
            amount: t("amount", lang),
            totalAmount: t("totalAmount", lang),
            registerInvoice: t("registerInvoice", lang),
            saving: t("saving", lang),
            cancel: t("cancel", lang),
            invoiceEnterQty: t("invoiceEnterQty", lang),
          }}
        />
      )}
    </section>
  );
}
