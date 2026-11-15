export type Supplier = {
  id: number;
  supplierCode: string;
  name: string;
  ediEnabled: boolean;
  createdAt: string;
};

export type PackagingType = "SINGLE" | "MASTER" | "MIXED";

export type Item = {
  id: number;
  itemCode: string;
  name: string;
  unitOfMeasure: string;
  packagingType: PackagingType;
  active: boolean;
  createdAt: string;
};

export type Plant = {
  id: number;
  plantCode: string;
  name: string;
  address: string;
  active: boolean;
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

function isPackagingType(value: unknown): value is PackagingType {
  return value === "SINGLE" || value === "MASTER" || value === "MIXED";
}

function isItem(value: unknown): value is Item {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "name" in value && typeof value.name === "string"
    && "unitOfMeasure" in value && typeof value.unitOfMeasure === "string"
    && "packagingType" in value && isPackagingType(value.packagingType)
    && "active" in value && typeof value.active === "boolean"
    && "createdAt" in value && typeof value.createdAt === "string";
}

function isPlant(value: unknown): value is Plant {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "plantCode" in value && typeof value.plantCode === "string"
    && "name" in value && typeof value.name === "string"
    && "address" in value && typeof value.address === "string"
    && "active" in value && typeof value.active === "boolean"
    && "createdAt" in value && typeof value.createdAt === "string";
}

async function fetchList<T>(
  path: string,
  guard: (value: unknown) => value is T,
  label: string,
  q?: string,
): Promise<T[] | null> {
  try {
    const trimmed = q?.trim();
    const url = trimmed
      ? `${backend}${path}?q=${encodeURIComponent(trimmed)}`
      : `${backend}${path}`;
    const res = await fetch(url, {
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`${label} API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!Array.isArray(data) || !data.every(guard)) {
      throw new Error(`${label} API returned an invalid response`);
    }
    return data;
  } catch (error) {
    console.error(`Unable to load ${label.toLowerCase()}s.`, error);
    return null;
  }
}

/** Returns null on failure so the page can display its localized error state. */
export async function fetchSuppliers(): Promise<Supplier[] | null> {
  return fetchList("/api/masterdata/suppliers", isSupplier, "Supplier");
}

export async function fetchItems(q?: string): Promise<Item[] | null> {
  return fetchList("/api/masterdata/items", isItem, "Item", q);
}

export async function fetchPlants(q?: string): Promise<Plant[] | null> {
  return fetchList("/api/masterdata/plants", isPlant, "Plant", q);
}
