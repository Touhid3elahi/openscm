export type Supplier = {
  id: number;
  supplierCode: string;
  name: string;
  ediEnabled: boolean;
  createdAt: string;
};

const backend = process.env.BACKEND_URL ?? "http://localhost:8081";

function isSupplier(value: unknown): value is Supplier {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "supplierCode" in value && typeof value.supplierCode === "string"
    && "name" in value && typeof value.name === "string"
    && "ediEnabled" in value && typeof value.ediEnabled === "boolean"
    && "createdAt" in value && typeof value.createdAt === "string";
}

/** Returns null on failure so the page can display its localized error state. */
export async function fetchSuppliers(): Promise<Supplier[] | null> {
  try {
    const res = await fetch(`${backend}/api/masterdata/suppliers`, {
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Supplier API returned HTTP ${res.status}`);
    const suppliers: unknown = await res.json();
    if (!Array.isArray(suppliers) || !suppliers.every(isSupplier)) {
      throw new Error("Supplier API returned an invalid response");
    }
    return suppliers;
  } catch (error) {
    console.error("Unable to load suppliers.", error);
    return null;
  }
}
