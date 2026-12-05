import Link from "next/link";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { fetchGoodsReceipts } from "@/lib/api";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

type SearchParams = {
  poNo?: string;
  page?: string;
};

function buildPageHref(poNo: string, page: number): string {
  const qs = new URLSearchParams();
  if (poNo) qs.set("poNo", poNo);
  if (page > 0) qs.set("page", String(page));
  const s = qs.toString();
  return s ? `/receiving/receipts?${s}` : "/receiving/receipts";
}

export default async function GoodsReceiptsPage({
  searchParams,
}: {
  searchParams: Promise<SearchParams>;
}) {
  const sp = await searchParams;
  const poNo = sp.poNo?.trim() ?? "";
  const parsedPage = Number.parseInt(sp.page ?? "0", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 0 ? parsedPage : 0;

  const [receiptsPage, lang] = await Promise.all([
    fetchGoodsReceipts({ poNo, page, size: 20 }),
    getLang(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("receiving", lang)} / {t("goodsReceipts", lang)}
      </h1>

      <form
        method="GET"
        className="flex flex-wrap items-end gap-3 rounded-lg border border-slate-200 bg-white p-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="poNo" className="text-xs font-medium text-slate-600">
            {t("poNo", lang)}
          </label>
          <Input id="poNo" name="poNo" defaultValue={poNo} className="w-56 bg-white font-mono" />
        </div>
        <div className="flex items-center gap-2">
          <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            {t("search", lang)}
          </Button>
          {poNo && (
            <Button asChild variant="outline" size="sm">
              <Link href="/receiving/receipts">{t("clear", lang)}</Link>
            </Button>
          )}
        </div>
      </form>

      {receiptsPage === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : (
        <>
          <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
            <table className="w-full min-w-[40rem] text-sm">
              <thead className="bg-slate-100 text-left text-slate-600">
                <tr>
                  <th className="px-4 py-2">{t("grNo", lang)}</th>
                  <th className="px-4 py-2">{t("poNo", lang)}</th>
                  <th className="px-4 py-2">{t("receivedDate", lang)}</th>
                  <th className="px-4 py-2">{t("receivedBy", lang)}</th>
                  <th className="px-4 py-2">{t("remarks", lang)}</th>
                </tr>
              </thead>
              <tbody>
                {receiptsPage.content.length === 0 && (
                  <tr>
                    <td colSpan={5} className="px-4 py-6 text-slate-500">
                      {t("noGoodsReceipts", lang)}
                    </td>
                  </tr>
                )}
                {receiptsPage.content.map((gr) => (
                  <tr key={gr.id} className="border-t border-slate-100 hover:bg-slate-50">
                    <td className="px-4 py-2 font-mono">{gr.grNo}</td>
                    <td className="px-4 py-2 font-mono">
                      <Link
                        href={`/purchasing/orders/${encodeURIComponent(gr.poNo)}`}
                        className="text-blue-700 hover:underline"
                      >
                        {gr.poNo}
                      </Link>
                    </td>
                    <td className="px-4 py-2">{gr.receivedDate}</td>
                    <td className="px-4 py-2 font-mono text-xs">{gr.receivedBy}</td>
                    <td className="px-4 py-2 text-slate-600">{gr.remarks ?? ""}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {receiptsPage.totalPages > 1 && (
            <div className="flex items-center justify-between text-sm text-slate-600">
              <span>
                {t("pageOf", lang)} {receiptsPage.page + 1} / {receiptsPage.totalPages}
              </span>
              <div className="flex gap-2">
                {receiptsPage.page > 0 && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(poNo, receiptsPage.page - 1)}>{t("previous", lang)}</Link>
                  </Button>
                )}
                {receiptsPage.page + 1 < receiptsPage.totalPages && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(poNo, receiptsPage.page + 1)}>{t("next", lang)}</Link>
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
