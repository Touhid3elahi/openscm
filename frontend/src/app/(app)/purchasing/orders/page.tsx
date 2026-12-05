import Link from "next/link";
import { PurchaseOrderStatusBadge } from "@/components/purchasing/PurchaseOrderStatusBadge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { fetchPurchaseOrders, fetchSuppliers } from "@/lib/api";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

type SearchParams = {
  supplierCode?: string;
  status?: string;
  orderDateFrom?: string;
  orderDateTo?: string;
  page?: string;
};

function buildPageHref(params: SearchParams, page: number): string {
  const qs = new URLSearchParams();
  if (params.supplierCode?.trim()) qs.set("supplierCode", params.supplierCode.trim());
  if (params.status?.trim()) qs.set("status", params.status.trim());
  if (params.orderDateFrom?.trim()) qs.set("orderDateFrom", params.orderDateFrom.trim());
  if (params.orderDateTo?.trim()) qs.set("orderDateTo", params.orderDateTo.trim());
  if (page > 0) qs.set("page", String(page));
  const s = qs.toString();
  return s ? `/purchasing/orders?${s}` : "/purchasing/orders";
}

export default async function PurchaseOrdersPage({
  searchParams,
}: {
  searchParams: Promise<SearchParams>;
}) {
  const sp = await searchParams;
  const supplierCode = sp.supplierCode?.trim() ?? "";
  const status = sp.status?.trim() ?? "";
  const orderDateFrom = sp.orderDateFrom?.trim() ?? "";
  const orderDateTo = sp.orderDateTo?.trim() ?? "";
  const parsedPage = Number.parseInt(sp.page ?? "0", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 0 ? parsedPage : 0;

  const [ordersPage, suppliers, lang] = await Promise.all([
    fetchPurchaseOrders({
      supplierCode,
      status,
      orderDateFrom,
      orderDateTo,
      page,
      size: 20,
    }),
    fetchSuppliers(),
    getLang(),
  ]);

  const hasFilters = Boolean(supplierCode || status || orderDateFrom || orderDateTo);

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-bold">
          {t("purchasing", lang)} / {t("purchaseOrders", lang)}
        </h1>
        <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
          <Link href="/purchasing/orders/new">+ {t("newPurchaseOrder", lang)}</Link>
        </Button>
      </div>

      <form
        method="GET"
        className="flex flex-wrap items-end gap-3 rounded-lg border border-slate-200 bg-white p-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="supplierCode" className="text-xs font-medium text-slate-600">
            {t("supplier", lang)}
          </label>
          <select
            id="supplierCode"
            name="supplierCode"
            defaultValue={supplierCode}
            className="h-9 w-48 rounded-md border border-slate-200 bg-white px-2 text-sm"
          >
            <option value="">{t("all", lang)}</option>
            {(suppliers ?? []).map((s) => (
              <option key={s.supplierCode} value={s.supplierCode}>
                {s.supplierCode} — {s.name}
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="status" className="text-xs font-medium text-slate-600">
            {t("status", lang)}
          </label>
          <select
            id="status"
            name="status"
            defaultValue={status}
            className="h-9 w-36 rounded-md border border-slate-200 bg-white px-2 text-sm"
          >
            <option value="">{t("all", lang)}</option>
            <option value="DRAFT">{t("statusDraft", lang)}</option>
            <option value="SUBMITTED">{t("statusSubmitted", lang)}</option>
            <option value="APPROVED">{t("statusApproved", lang)}</option>
            <option value="REJECTED">{t("statusRejected", lang)}</option>
            <option value="PARTIALLY_RECEIVED">{t("statusPartiallyReceived", lang)}</option>
            <option value="RECEIVED">{t("statusReceived", lang)}</option>
          </select>
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="orderDateFrom" className="text-xs font-medium text-slate-600">
            {t("orderDateFrom", lang)}
          </label>
          <Input
            id="orderDateFrom"
            name="orderDateFrom"
            type="date"
            defaultValue={orderDateFrom}
            className="w-40 bg-white"
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="orderDateTo" className="text-xs font-medium text-slate-600">
            {t("orderDateTo", lang)}
          </label>
          <Input
            id="orderDateTo"
            name="orderDateTo"
            type="date"
            defaultValue={orderDateTo}
            className="w-40 bg-white"
          />
        </div>

        <div className="flex items-center gap-2">
          <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            {t("search", lang)}
          </Button>
          {hasFilters && (
            <Button asChild variant="outline" size="sm">
              <Link href="/purchasing/orders">{t("clear", lang)}</Link>
            </Button>
          )}
        </div>
      </form>

      {ordersPage === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : (
        <>
          <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
            <table className="w-full min-w-[46rem] text-sm">
              <thead className="bg-slate-100 text-left text-slate-600">
                <tr>
                  <th className="px-4 py-2">{t("poNo", lang)}</th>
                  <th className="px-4 py-2">{t("supplier", lang)}</th>
                  <th className="px-4 py-2">{t("plant", lang)}</th>
                  <th className="px-4 py-2">{t("orderDate", lang)}</th>
                  <th className="px-4 py-2">{t("status", lang)}</th>
                  <th className="px-4 py-2 text-right">{t("totalAmount", lang)}</th>
                </tr>
              </thead>
              <tbody>
                {ordersPage.content.length === 0 && (
                  <tr>
                    <td colSpan={6} className="px-4 py-6 text-slate-500">
                      {t("noPurchaseOrders", lang)}
                    </td>
                  </tr>
                )}
                {ordersPage.content.map((po) => (
                  <tr key={po.id} className="border-t border-slate-100 hover:bg-slate-50">
                    <td className="px-4 py-2 font-mono">
                      <Link
                        href={`/purchasing/orders/${encodeURIComponent(po.poNo)}`}
                        className="text-blue-700 hover:underline"
                      >
                        {po.poNo}
                      </Link>
                    </td>
                    <td className="px-4 py-2 font-mono">{po.supplierCode}</td>
                    <td className="px-4 py-2 font-mono">{po.plantCode}</td>
                    <td className="px-4 py-2">{po.orderDate}</td>
                    <td className="px-4 py-2">
                      <PurchaseOrderStatusBadge status={po.status} lang={lang} />
                    </td>
                    <td className="px-4 py-2 text-right font-mono">
                      {po.currency} {po.totalAmount.toLocaleString()}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {ordersPage.totalPages > 1 && (
            <div className="flex items-center justify-between text-sm text-slate-600">
              <span>
                {t("pageOf", lang)} {ordersPage.page + 1} / {ordersPage.totalPages}
              </span>
              <div className="flex gap-2">
                {ordersPage.page > 0 && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(sp, ordersPage.page - 1)}>{t("previous", lang)}</Link>
                  </Button>
                )}
                {ordersPage.page + 1 < ordersPage.totalPages && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(sp, ordersPage.page + 1)}>{t("next", lang)}</Link>
                  </Button>
                )}
              </div>
            </div>
          )}
        </>
      )}
    </section>
  );
}
