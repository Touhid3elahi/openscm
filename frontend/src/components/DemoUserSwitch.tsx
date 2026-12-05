import { setDemoUser } from "@/app/actions";
import { DEMO_USERS, type DemoUser } from "@/lib/demoUser";
import { t, type Lang } from "@/lib/i18n";

export function DemoUserSwitch({ demoUser, lang }: { demoUser: DemoUser; lang: Lang }) {
  return (
    <form className="flex flex-col gap-1.5 px-3 py-3">
      <span className="text-xs font-medium text-slate-500">{t("demoUserLabel", lang)}</span>
      <div className="flex flex-wrap gap-1">
        {DEMO_USERS.map((u) => (
          <button
            key={u}
            formAction={async () => {
              "use server";
              await setDemoUser(u);
            }}
            aria-pressed={demoUser === u}
            className={`rounded px-2 py-0.5 text-xs ${
              demoUser === u ? "bg-blue-800 text-white" : "text-slate-500 hover:bg-slate-100"
            }`}
          >
            {u}
          </button>
        ))}
      </div>
    </form>
  );
}
