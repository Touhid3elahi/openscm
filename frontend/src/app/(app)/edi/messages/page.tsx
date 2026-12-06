import Link from "next/link";
import { EdiMessageTable } from "@/components/edi/EdiMessageTable";
import { Button } from "@/components/ui/button";
import { EdiUploadForm } from "@/components/edi/EdiUploadForm";
import { Input } from "@/components/ui/input";
import { fetchEdiMessages } from "@/lib/api";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export const dynamic = "force-dynamic";

type SearchParams = {
  poNo?: string;
  type?: string;
  page?: string;
};

const TRANSACTION_SETS = [
  ["850", "purchaseOrderEdi850"],
  ["856", "asnShipNotice856"],
  ["810", "invoiceEdi810"],
  ["997", "functionalAck997"],
] as const;

function buildPageHref(poNo: string, type: string, page: number): string {
  const qs = new URLSearchParams();
  if (poNo) qs.set("poNo", poNo);
  if (type) qs.set("type", type);
  if (page > 0) qs.set("page", String(page));
  const s = qs.toString();
  return s ? `/edi/messages?${s}` : "/edi/messages";
}

export default async function EdiMessagesPage({
  searchParams,
}: {
  searchParams: Promise<SearchParams>;
}) {
  const sp = await searchParams;
  const poNo = sp.poNo?.trim() ?? "";
  const type = TRANSACTION_SETS.some(([value]) => value === sp.type) ? (sp.type ?? "") : "";
  const parsedPage = Number.parseInt(sp.page ?? "0", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 0 ? parsedPage : 0;

  const [messagesPage, lang, demoUser] = await Promise.all([
    fetchEdiMessages({ poNo, type, page, size: 20 }),
    getLang(),
    getDemoUser(),
  ]);

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">
        {t("edi", lang)} / {t("ediMessages", lang)}
      </h1>

      <EdiUploadForm
        demoUser={demoUser}
        labels={{
          title: t("uploadEdiFile", lang),
          hint: t("uploadEdiFileHint", lang),
          upload: t("uploadEdiFile", lang),
          uploading: t("uploading", lang),
          chooseFile: t("chooseFile", lang),
          accepted: t("ediFileAccepted", lang),
          rejected: t("ediFileRejected", lang),
          details: t("details", lang),
          refresh: t("refresh", lang),
        }}
      />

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
        <div className="flex flex-col gap-1">
          <label htmlFor="type" className="text-xs font-medium text-slate-600">
            {t("transactionSet", lang)}
          </label>
          <select
            id="type"
            name="type"
            defaultValue={type}
            className="h-9 rounded-md border border-slate-200 bg-white px-3 text-sm"
          >
            <option value="">{t("all", lang)}</option>
            {TRANSACTION_SETS.map(([value, label]) => (
              <option key={value} value={value}>
                {t(label, lang)}
              </option>
            ))}
          </select>
        </div>
        <div className="flex items-center gap-2">
          <Button type="submit" size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            {t("search", lang)}
          </Button>
          {(poNo || type) && (
            <Button asChild variant="outline" size="sm">
              <Link href="/edi/messages">{t("clear", lang)}</Link>
            </Button>
          )}
        </div>
      </form>

      {messagesPage === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : (
        <>
          {messagesPage.content.length === 0 ? (
            <p className="rounded-lg border border-slate-200 bg-white p-4 text-sm text-slate-500">
              {t("noEdiMessages", lang)}
            </p>
          ) : (
            <EdiMessageTable messages={messagesPage.content} lang={lang} showPoNo />
          )}

          {messagesPage.totalPages > 1 && (
            <div className="flex items-center justify-between text-sm text-slate-600">
              <span>
                {t("pageOf", lang)} {messagesPage.page + 1} / {messagesPage.totalPages}
              </span>
              <div className="flex gap-2">
                {messagesPage.page > 0 && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(poNo, type, messagesPage.page - 1)}>{t("previous", lang)}</Link>
                  </Button>
                )}
                {messagesPage.page + 1 < messagesPage.totalPages && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={buildPageHref(poNo, type, messagesPage.page + 1)}>{t("next", lang)}</Link>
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
