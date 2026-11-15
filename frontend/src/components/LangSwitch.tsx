import { setLang } from "@/app/actions";
import type { Lang } from "@/lib/i18n";

export function LangSwitch({ lang }: { lang: Lang }) {
  const btn = (l: Lang, label: string) => (
    <button
      formAction={async () => {
        "use server";
        await setLang(l);
      }}
      className={`rounded px-2 py-0.5 text-xs ${lang === l ? "bg-blue-800 text-white" : "text-slate-500 hover:bg-slate-100"}`}
    >
      {label}
    </button>
  );
  return (
    <form className="flex gap-1 rounded border border-slate-200 p-0.5">
      {btn("ja", "日本語")}
      {btn("en", "EN")}
    </form>
  );
}
