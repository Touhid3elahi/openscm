export type Lang = "ja" | "en";

const dict = {
  appName: { ja: "OpenSCM", en: "OpenSCM" },
  dashboard: { ja: "ダッシュボード", en: "Dashboard" },
  masterdata: { ja: "マスタ", en: "Master data" },
  suppliers: { ja: "仕入先", en: "Suppliers" },
  items: { ja: "品目", en: "Items" },
  plants: { ja: "工場・倉庫", en: "Plants" },
  purchasing: { ja: "購買", en: "Purchasing" },
  shipping: { ja: "出荷", en: "Shipping" },
  invoice: { ja: "請求", en: "Invoice" },
  supplierCode: { ja: "仕入先コード", en: "Supplier code" },
  itemCode: { ja: "品目コード", en: "Item code" },
  plantCode: { ja: "工場コード", en: "Plant code" },
  name: { ja: "名称", en: "Name" },
  unitOfMeasure: { ja: "単位", en: "UoM" },
  packagingType: { ja: "荷姿", en: "Packaging" },
  address: { ja: "住所", en: "Address" },
  status: { ja: "状態", en: "Status" },
  active: { ja: "有効", en: "Active" },
  inactive: { ja: "無効", en: "Inactive" },
  edi: { ja: "EDI", en: "EDI" },
  createdAt: { ja: "登録日時", en: "Created at" },
  searchPlaceholder: { ja: "コード・名称で検索", en: "Search by code or name" },
  search: { ja: "検索", en: "Search" },
  clear: { ja: "クリア", en: "Clear" },
  login: { ja: "ログイン", en: "Sign in" },
  username: { ja: "ユーザーID", en: "Username" },
  password: { ja: "パスワード", en: "Password" },
  demoLogin: { ja: "デモに入る", en: "Enter demo" },
  demoNotice: {
    ja: "ログイン画面のデモです。認証情報は入力できず、送信もされません。Keycloak 認証は今後実装予定です。",
    en: "UI demo only. Credentials cannot be entered or submitted. Keycloak sign-in is not implemented yet.",
  },
  demoUser: { ja: "buyer.admin（デモ）", en: "buyer.admin (demo)" },
  backToLogin: { ja: "ログイン画面へ", en: "Back to sign-in" },
  portal: { ja: "ポータル", en: "Portal" },
  noSuppliers: { ja: "仕入先がありません。", en: "No suppliers found." },
  noItems: { ja: "品目がありません。", en: "No items found." },
  noPlants: { ja: "工場・倉庫がありません。", en: "No plants found." },
  backendDown: {
    ja: "データを読み込めません。バックエンドの起動と BACKEND_URL の設定を確認し、再読み込みしてください。",
    en: "Unable to load data. Check that the backend is running and BACKEND_URL is correct, then reload.",
  },
  comingSoon: { ja: "準備中", en: "Coming soon" },
} as const;

export type Key = keyof typeof dict;

export function t(key: Key, lang: Lang = "ja"): string {
  return dict[key][lang];
}

/** Current UI language, read from the `lang` cookie (server side). Default: ja. */
export async function getLang(): Promise<Lang> {
  const { cookies } = await import("next/headers");
  const v = (await cookies()).get("lang")?.value;
  return v === "en" ? "en" : "ja";
}
