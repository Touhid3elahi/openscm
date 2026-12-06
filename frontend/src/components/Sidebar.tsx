import Link from "next/link";
import { DemoUserSwitch } from "@/components/DemoUserSwitch";
import type { DemoUser } from "@/lib/demoUser";
import { t, type Key, type Lang } from "@/lib/i18n";

const items: { href: string; label: Key; ready: boolean }[] = [
  { href: "/dashboard", label: "dashboard", ready: true },
  { href: "/masterdata/suppliers", label: "suppliers", ready: true },
  { href: "/masterdata/items", label: "items", ready: true },
  { href: "/masterdata/plants", label: "plants", ready: true },
  { href: "/purchasing/orders", label: "purchasing", ready: true },
  { href: "/receiving/receipts", label: "receiving", ready: true },
  { href: "/shipping/shipments", label: "shipping", ready: true },
  { href: "/invoices", label: "invoice", ready: true },
  { href: "/edi/messages", label: "edi", ready: true },
];

export function Sidebar({ lang, demoUser }: { lang: Lang; demoUser: DemoUser }) {
  return (
    <aside className="flex w-36 shrink-0 flex-col border-r border-slate-200 bg-white sm:w-56">
      <div className="px-5 py-4 text-lg font-bold text-blue-900">{t("appName", lang)}</div>
      <nav className="flex flex-1 flex-col gap-1 px-3">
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
      <div className="border-t border-slate-200">
        <DemoUserSwitch demoUser={demoUser} lang={lang} />
      </div>
    </aside>
  );
}
