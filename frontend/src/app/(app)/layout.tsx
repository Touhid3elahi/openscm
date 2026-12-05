import Link from "next/link";
import { Sidebar } from "@/components/Sidebar";
import { LangSwitch } from "@/components/LangSwitch";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t } from "@/lib/i18n";

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  const [lang, demoUser] = await Promise.all([getLang(), getDemoUser()]);
  return (
    <div className="flex min-h-screen">
      <Sidebar lang={lang} demoUser={demoUser} />
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex min-h-14 flex-wrap items-center justify-end gap-4 border-b border-slate-200 bg-white px-4 py-2 text-sm">
          <LangSwitch lang={lang} />
          <Link href="/login" className="text-blue-700 hover:underline">
            {t("backToLogin", lang)}
          </Link>
        </header>
        <main className="flex-1 p-4 sm:p-6">{children}</main>
      </div>
    </div>
  );
}
