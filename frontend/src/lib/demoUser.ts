export type DemoUser = "buyer1" | "buyer2" | "approver1" | "supplier1";

export const DEMO_USERS: DemoUser[] = ["buyer1", "buyer2", "approver1", "supplier1"];

/** Supplier portal users and the supplier they are linked to (the backend enforces the same scope). */
export const SUPPLIER_USERS: Partial<Record<DemoUser, string>> = { supplier1: "SUP001" };

export const DEMO_USER_COOKIE = "demoUser";

const DEFAULT_DEMO_USER: DemoUser = "buyer1";

export function isDemoUser(value: string | undefined): value is DemoUser {
  return value === "buyer1" || value === "buyer2" || value === "approver1" || value === "supplier1";
}

/**
 * Current demo user, read from the `demoUser` cookie (server side). Default: buyer1.
 * Mirrors the backend's `DevHeaderCurrentUserProvider` allow-list, used until Keycloak
 * authentication (#5) is wired in.
 */
export async function getDemoUser(): Promise<DemoUser> {
  try {
    const { cookies } = await import("next/headers");
    const v = (await cookies()).get(DEMO_USER_COOKIE)?.value;
    return isDemoUser(v) ? v : DEFAULT_DEMO_USER;
  } catch {
    return DEFAULT_DEMO_USER;
  }
}
