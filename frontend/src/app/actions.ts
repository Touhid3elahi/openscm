"use server";

import { cookies } from "next/headers";
import { revalidatePath } from "next/cache";
import { DEMO_USER_COOKIE, type DemoUser } from "@/lib/demoUser";
import type { Lang } from "@/lib/i18n";

export async function setLang(lang: Lang) {
  (await cookies()).set("lang", lang, { path: "/", maxAge: 60 * 60 * 24 * 365 });
  revalidatePath("/", "layout");
}

export async function setDemoUser(user: DemoUser) {
  (await cookies()).set(DEMO_USER_COOKIE, user, { path: "/", maxAge: 60 * 60 * 24 * 365 });
  revalidatePath("/", "layout");
}
