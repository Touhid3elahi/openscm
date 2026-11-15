import { fetchSuppliers } from "@/lib/api";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

export default async function SuppliersPage() {
  const [suppliers, lang] = await Promise.all([fetchSuppliers(), getLang()]);

  return (
    <section>
      <h1 className="mb-4 text-xl font-bold">
        {t("masterdata", lang)} / {t("suppliers", lang)}
      </h1>

      {suppliers === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">{t("backendDown", lang)}</p>
      ) : (
        <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
          <table className="w-full min-w-[36rem] text-sm">
            <thead className="bg-slate-100 text-left text-slate-600">
              <tr>
                <th className="px-4 py-2">{t("supplierCode", lang)}</th>
                <th className="px-4 py-2">{t("name", lang)}</th>
                <th className="px-4 py-2">{t("edi", lang)}</th>
                <th className="px-4 py-2">{t("createdAt", lang)}</th>
              </tr>
            </thead>
            <tbody>
              {suppliers.length === 0 && (
                <tr>
                  <td colSpan={4} className="px-4 py-4 text-slate-500">{t("noSuppliers", lang)}</td>
                </tr>
              )}
              {suppliers.map((s) => (
                <tr key={s.id} className="border-t border-slate-100">
                  <td className="px-4 py-2 font-mono">{s.supplierCode}</td>
                  <td className="px-4 py-2">{s.name}</td>
                  <td className="px-4 py-2">
                    {s.ediEnabled ? (
                      <span className="rounded bg-green-100 px-2 py-0.5 text-xs text-green-800">EDI</span>
                    ) : (
                      <span className="rounded bg-slate-100 px-2 py-0.5 text-xs text-slate-500">{t("portal", lang)}</span>
                    )}
                  </td>
                  <td className="px-4 py-2 text-slate-500">{s.createdAt.replace("T", " ").slice(0, 16)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
