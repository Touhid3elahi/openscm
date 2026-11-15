import Link from "next/link";
import { t, type Key, type Lang } from "@/lib/i18n";

const items: { href: string; label: Key; ready: boolean }[] = [
  { href: "/masterdata/suppliers", label: "suppliers", ready: true },
  { href: "/masterdata/items", label: "items", ready: true },
  { href: "/masterdata/plants", label: "plants", ready: true },
  { href: "/purchasing/orders", label: "purchasing", ready: true },
  { href: "#", label: "shipping", ready: false },
  { href: "#", label: "invoice", ready: false },
];

export function Sidebar({ lang }: { lang: Lang }) {
  return (
    <aside className="w-36 shrink-0 border-r border-slate-200 bg-white sm:w-56">
      <div className="px-5 py-4 text-lg font-bold text-blue-900">{t("appName", lang)}</div>
      <nav className="flex flex-col gap-1 px-3">
        {items.map((i) =>
          i.ready ? (
            <Link key={i.label} href={i.href} className="rounded px-3 py-2 text-sm hover:bg-blue-50">
              {t(i.label, lang)}
            </Link>
          ) : (
            <span key={i.label} className="flex flex-col gap-1 rounded px-3 py-2 text-sm text-slate-400 sm:flex-row sm:justify-between">
              {t(i.label, lang)} <span className="text-xs">{t("comingSoon", lang)}</span>
            </span>
          ),
        )}
      </nav>
    </aside>
  );
}
