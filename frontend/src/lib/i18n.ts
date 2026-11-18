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
  purchaseOrders: { ja: "発注一覧", en: "Purchase Orders" },
  newPurchaseOrder: { ja: "新規発注", en: "New Purchase Order" },
  poNo: { ja: "発注番号", en: "PO No." },
  supplier: { ja: "仕入先", en: "Supplier" },
  plant: { ja: "工場・倉庫", en: "Plant" },
  orderDate: { ja: "発注日", en: "Order date" },
  orderDateFrom: { ja: "発注日（自）", en: "Order date from" },
  orderDateTo: { ja: "発注日（至）", en: "Order date to" },
  currency: { ja: "通貨", en: "Currency" },
  totalAmount: { ja: "合計金額", en: "Total amount" },
  all: { ja: "すべて", en: "All" },
  statusDraft: { ja: "下書き", en: "DRAFT" },
  statusSubmitted: { ja: "提出済", en: "SUBMITTED" },
  noPurchaseOrders: { ja: "発注データがありません。", en: "No purchase orders found." },
  backToList: { ja: "一覧へ戻る", en: "Back to list" },
  lineNo: { ja: "行番号", en: "Line" },
  item: { ja: "品目", en: "Item" },
  quantity: { ja: "数量", en: "Quantity" },
  unitPrice: { ja: "単価", en: "Unit price" },
  amount: { ja: "金額", en: "Amount" },
  deliveryDate: { ja: "希望納期", en: "Delivery date" },
  addLine: { ja: "明細を追加", en: "Add line" },
  removeLine: { ja: "削除", en: "Remove" },
  saveDraft: { ja: "下書き保存", en: "Save draft" },
  submitOrder: { ja: "提出する", en: "Submit" },
  saving: { ja: "保存中...", en: "Saving..." },
  savedDraft: { ja: "下書きを保存しました。", en: "Draft saved." },
  submittedOrder: { ja: "発注を提出しました。", en: "Purchase order submitted." },
  selectOption: { ja: "選択してください", en: "Select..." },
  lines: { ja: "発注明細", en: "Order lines" },
  previous: { ja: "前へ", en: "Previous" },
  next: { ja: "次へ", en: "Next" },
  pageOf: { ja: "ページ", en: "Page" },
  poNotFound: { ja: "指定された発注が見つかりません。", en: "Purchase order not found." },
  readOnlySubmitted: {
    ja: "提出済みの発注は編集できません。",
    en: "Submitted purchase orders are read-only.",
  },
  requestedDeliveryDate: { ja: "希望納期（ヘッダ）", en: "Requested delivery date" },
  remarks: { ja: "備考", en: "Remarks" },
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
