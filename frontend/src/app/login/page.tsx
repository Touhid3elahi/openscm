import Link from "next/link";
import { getLang, t } from "@/lib/i18n";
import { LangSwitch } from "@/components/LangSwitch";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

// UI only for now. Keycloak (OIDC) login comes in issue #5.
export default async function LoginPage() {
  const lang = await getLang();
  return (
    <main className="flex min-h-screen items-center justify-center p-4">
      <section className="w-full max-w-sm rounded-lg border border-slate-200 bg-white p-6 shadow-sm" aria-labelledby="login-heading">
        <div className="mb-4 flex justify-end"><LangSwitch lang={lang} /></div>
        <h1 id="login-heading" className="mb-6 text-center text-xl font-bold text-blue-900">{t("appName", lang)}</h1>
        <Label htmlFor="username" className="mb-1">{t("username", lang)}</Label>
        <Input id="username" autoComplete="username" disabled className="mb-4" aria-describedby="demo-notice" />
        <Label htmlFor="password" className="mb-1">{t("password", lang)}</Label>
        <Input id="password" type="password" autoComplete="current-password" disabled className="mb-6" aria-describedby="demo-notice" />
        <Button asChild className="w-full bg-blue-800 text-white hover:bg-blue-900">
          <Link href="/masterdata/suppliers">{t("demoLogin", lang)}</Link>
        </Button>
        <p id="demo-notice" className="mt-4 text-center text-xs text-slate-500">{t("demoNotice", lang)}</p>
      </section>
    </main>
  );
}
