import Link from "next/link";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ShipmentStatusBadge } from "@/components/shipping/ShipmentStatusBadge";
import { fetchShipments, type ShipmentStatus } from "@/lib/api";
import { getDemoUser, SUPPLIER_USERS } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

type SearchParams = { poNo?: string; status?: string; page?: string };

const STATUSES: ShipmentStatus[] = ["DRAFT", "CONFIRMED", "CANCELLED"];

function buildPageHref(poNo: string, status: string, page: number): string {
  const qs = new URLSearchParams();
  if (poNo) qs.set("poNo", poNo);
  if (status) qs.set("status", status);
  if (page > 0) qs.set("page", String(page));
  const s = qs.toString();
  return s ? `/shipping/shipments?${s}` : "/shipping/shipments";
}

export default async function ShipmentsPage({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const sp = await searchParams;
  const poNo = sp.poNo?.trim() ?? "";
  const status = STATUSES.find((s) => s === sp.status) ?? undefined;
  const parsedPage = Number.parseInt(sp.page ?? "0", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 0 ? parsedPage : 0;

  const [shipmentsPage, lang, demoUser] = await Promise.all([
    fetchShipments({ poNo, status, page, size: 20 }),
    getLang(),
    getDemoUser(),
  ]);
  const supplierScope = SUPPLIER_USERS[demoUser];
  const statusLabel = (s: ShipmentStatus) =>
    t(s === "DRAFT" ? "statusDraft" : s === "CONFIRMED" ? "shipmentStatusConfirmed" : "shipmentStatusCancelled", lang);

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-bold">
          {t("shipping", lang)} / {t("shipments", lang)}
        </h1>
        <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
          <Link href="/shipping/shipments/new">{t("newShipment", lang)}</Link>
        </Button>
      </div>
      {supplierScope && (
        <p className="rounded border border-blue-200 bg-blue-50 px-4 py-2 text-sm text-blue-900">
          {t("supplierPortalView", lang)}: <span className="font-mono">{supplierScope}</span>
        </p>
      )}

      <form method="GET" className="flex flex-wrap items-end gap-3 rounded-lg border border-slate-200 bg-white p-4">
        <div className="flex flex-col gap-1">
          <label htmlFor="poNo" className="text-xs font-medium text-slate-600">{t("poNo", lang)}</label>
          <Input id="poNo" name="poNo" defaultValue={poNo} className="w-56 bg-white font-mono" />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="status" className="text-xs font-medium text-slate-600">{t("status", lang)}</label>
          <select id="status" name="status" defaultValue={status ?? ""}
            className="h-9 rounded-md border border-slate-300 bg-white px-2 text-sm">
            <option value="">{t("all", lang)}</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>{statusLabel(s)}</option>
            ))}
          </select>
        </div>
        <div className="flex items-center gap-2">
          <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">{t("search", lang)}</Button>
          {(poNo || status) && (
            <Button asChild variant="outline" size="sm">
              <Link href="/shipping/shipments">{t("clear", lang)}</Link>
            </Button>
          )}
        </div>
      </form>

      {shipmentsPage === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : shipmentsPage.content.length === 0 ? (
        <p className="rounded border border-slate-200 bg-white p-4 text-sm text-slate-500">{t("noShipments", lang)}</p>
      ) : (
        <>
          <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
            <table className="w-full min-w-[56rem] text-sm">
              <thead className="bg-slate-100 text-left text-slate-600">
                <tr>
                  <th className="px-4 py-2">{t("shipmentNo", lang)}</th>
                  <th className="px-4 py-2">{t("status", lang)}</th>
                  <th className="px-4 py-2">{t("poNo", lang)}</th>
                  <th className="px-4 py-2">{t("supplier", lang)}</th>
                  <th className="px-4 py-2">{t("shipToPlant", lang)}</th>
                  <th className="px-4 py-2">{t("shipDate", lang)}</th>
                  <th className="px-4 py-2">{t("eta", lang)}</th>
                  <th className="px-4 py-2">{t("carrier", lang)}</th>
                  <th className="px-4 py-2 text-right">{t("packages", lang)}</th>
                  <th className="px-4 py-2 text-right">{t("packedTotal", lang)}</th>
                </tr>
              </thead>
              <tbody>
                {shipmentsPage.content.map((s) => (
                  <tr key={s.id} className="border-t border-slate-100">
                    <td className="px-4 py-2 font-mono">
                      <Link href={`/shipping/shipments/${s.id}`} className="text-blue-700 hover:underline">{s.shipmentNo}</Link>
                    </td>
                    <td className="px-4 py-2"><ShipmentStatusBadge status={s.status} lang={lang} /></td>
                    <td className="px-4 py-2 font-mono">
                      <Link href={`/purchasing/orders/${encodeURIComponent(s.poNo)}`} className="text-blue-700 hover:underline">{s.poNo}</Link>
                    </td>
                    <td className="px-4 py-2 font-mono">{s.supplierCode}</td>
                    <td className="px-4 py-2 font-mono">{s.shipToPlantCode}</td>
                    <td className="px-4 py-2">{s.shipDate}</td>
                    <td className="px-4 py-2">{s.eta ?? ""}</td>
                    <td className="px-4 py-2">{s.carrier ?? ""}</td>
                    <td className="px-4 py-2 text-right font-mono">{s.packageCount}</td>
                    <td className="px-4 py-2 text-right font-mono">{s.totalQty}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {shipmentsPage.totalPages > 1 && (
            <div className="flex items-center justify-end gap-3 text-sm">
              {page > 0 && (
                <Link href={buildPageHref(poNo, status ?? "", page - 1)} className="text-blue-700 hover:underline">
                  {t("previous", lang)}
                </Link>
              )}
              <span className="text-slate-500">{page + 1} / {shipmentsPage.totalPages}</span>
              {page + 1 < shipmentsPage.totalPages && (
                <Link href={buildPageHref(poNo, status ?? "", page + 1)} className="text-blue-700 hover:underline">
                  {t("next", lang)}
                </Link>
              )}
            </div>
          )}
        </>
      )}
    </section>
  );
}
