import { EdiMessageTable } from "@/components/edi/EdiMessageTable";
import type { EdiMessage } from "@/lib/api";
import { t, type Lang } from "@/lib/i18n";

/** EDI messages generated for one purchase order (shown on the PO detail page). */
export function EdiSection({ messages, lang }: { messages: EdiMessage[] | null; lang: Lang }) {
  return (
    <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
      <h2 className="text-base font-semibold text-slate-800">{t("edi", lang)}</h2>

      {messages === null ? (
        <p role="alert" className="text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : messages.length === 0 ? (
        <p className="text-sm text-slate-500">{t("noEdiMessages", lang)}</p>
      ) : (
        <EdiMessageTable messages={messages} lang={lang} showPoNo={false} />
      )}
    </div>
  );
}
