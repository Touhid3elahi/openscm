import Link from "next/link";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { fetchItems } from "@/lib/api";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

export default async function ItemsPage({
  searchParams,
}: {
  searchParams: Promise<{ q?: string }>;
}) {
  const { q = "" } = await searchParams;
  const query = q.trim();
  const [items, lang] = await Promise.all([fetchItems(query), getLang()]);

  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-bold">
          {t("masterdata", lang)} / {t("items", lang)}
        </h1>

        <form method="GET" className="flex items-center gap-2">
          <Input
            name="q"
            defaultValue={query}
            placeholder={t("searchPlaceholder", lang)}
            className="w-56 bg-white"
            aria-label={t("searchPlaceholder", lang)}
          />
          <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            {t("search", lang)}
          </Button>
          {query && (
            <Button asChild variant="outline" size="sm">
              <Link href="/masterdata/items">{t("clear", lang)}</Link>
            </Button>
          )}
        </form>
      </div>

      {items === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">{t("backendDown", lang)}</p>
      ) : (
        <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
          <table className="w-full min-w-[40rem] text-sm">
            <thead className="bg-slate-100 text-left text-slate-600">
              <tr>
                <th className="px-4 py-2">{t("itemCode", lang)}</th>
                <th className="px-4 py-2">{t("name", lang)}</th>
                <th className="px-4 py-2">{t("unitOfMeasure", lang)}</th>
                <th className="px-4 py-2">{t("packagingType", lang)}</th>
                <th className="px-4 py-2">{t("status", lang)}</th>
                <th className="px-4 py-2">{t("createdAt", lang)}</th>
              </tr>
            </thead>
            <tbody>
              {items.length === 0 && (
                <tr>
                  <td colSpan={6} className="px-4 py-4 text-slate-500">{t("noItems", lang)}</td>
                </tr>
              )}
              {items.map((item) => (
                <tr key={item.id} className="border-t border-slate-100">
                  <td className="px-4 py-2 font-mono">{item.itemCode}</td>
                  <td className="px-4 py-2">{item.name}</td>
                  <td className="px-4 py-2">{item.unitOfMeasure}</td>
                  <td className="px-4 py-2">
                    <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-700">{item.packagingType}</span>
                  </td>
                  <td className="px-4 py-2">
                    {item.active ? (
                      <span className="rounded bg-green-100 px-2 py-0.5 text-xs text-green-800">{t("active", lang)}</span>
                    ) : (
                      <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-500">{t("inactive", lang)}</span>
                    )}
                  </td>
                  <td className="px-4 py-2 text-slate-500">{item.createdAt.replace("T", " ").slice(0, 16)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
