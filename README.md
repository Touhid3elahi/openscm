# OpenSCM

[![CI](https://github.com/Touhid3elahi/openscm/actions/workflows/ci.yml/badge.svg)](https://github.com/Touhid3elahi/openscm/actions/workflows/ci.yml)

Procure-to-Pay + X12 EDI platform: a Spring Boot modular monolith with a Next.js portal. A portfolio project; all data is dummy data.

## Features

- **Purchase orders with approval**: DRAFT, SUBMITTED, APPROVED or REJECTED (reopenable). The approver must differ from the creator (separation of duties); every transition uses optimistic locking.
- **Goods receipt**: partial and full receipts against approved orders. The order row is locked while posting, so cumulative received quantity can never exceed the ordered quantity.
- **3-way match**: invoice vs. PO vs. receipts, per line, with a configurable price tolerance (default 2%). Mismatches put the invoice ON_HOLD with per-line reasons; a hold can be released or rejected with a comment by someone other than the invoice creator.
- **X12 850 generation**: approving a PO builds an outbound 850 (version 002003) and stores it; the raw text can be downloaded.
- **X12 856 ASN inbound**: an uploaded ASN is validated (envelope, control numbers, segment count) and becomes an expected receipt that pre-fills the goods receipt form; quantities beyond the remaining order are flagged as line exceptions.
- **X12 810 invoice inbound**: an uploaded 810 is validated (envelope, TDS total = sum of line amounts at the currency's scale) and becomes a supplier invoice (source EDI) that runs through the normal 3-way match. Duplicate supplier invoice numbers are rejected race-safely, and event handling is idempotent.
- **X12 997 functional acknowledgment outbound**: every readable inbound 856/810 is answered with a 997 once processing finishes (AK5 `A` accepted, `E` accepted with ASN line exceptions, `R` rejected); exactly one 997 per inbound file, even on event redelivery. The inbound message detail shows it with a download link.
- **Supplier ship confirmation (portal ASN)**: a supplier user (`supplier1`, linked to SUP001) sees only its own POs and shipments (enforced in the backend), creates a shipment from an approved PO, packs it into SINGLE / MIXED cartons and MASTER pallets, and confirms it. Packed quantity per line may not exceed ordered - received - in transit (checked under the PO row lock, so concurrent confirmations cannot over-ship). Confirmation creates the same expected receipt as an inbound 856 (source PORTAL), so the goods receipt form is pre-filled either way. A shipment can be cancelled until goods are received.
- **Shipping labels**: 4x6 inch PDF per package (or all packages of a shipment) with shipment, PO, supplier, ship-to plant, contents and a Code128 barcode of the package number (OpenPDF). Printing again is a reissue: the print count goes up and the reissue is audited.
- **Supplier performance dashboard** (landing page): per supplier PO count, PO amount per currency (never summed across currencies), on-time delivery rate, fill rate, invoice hold rate, average approval lead time and ASN exception rate for a date range, plus current PO/invoice status counts and EDI messages of the last 30 days. Read-only `reporting` module that reads other modules only through their public query interfaces.
- **Audit trail**: every domain event is recorded by the audit module.
- **Bilingual UI**: Japanese and English (ja/en).

## Architecture

Modules live as top-level packages under `com.openscm` and are verified by Spring Modulith (no cycles, no reaching into another module's internals). They talk through public query interfaces or domain events. Cross-module event records live in the `events` module.

```mermaid
flowchart LR
    subgraph core[Backend: modular monolith]
        masterdata[masterdata]
        purchasing[purchasing]
        receiving[receiving]
        invoice[invoice]
        edi[edi]
        reporting[reporting]
        shipping[shipping]
        audit[audit]
        identity[identity]
        events[[events]]
    end
    purchasing -- validates refs --> masterdata
    receiving -- PurchaseOrderQuery --> purchasing
    invoice -- PurchaseOrderQuery --> purchasing
    invoice -- GoodsReceiptQuery --> receiving
    edi -- PurchaseOrderQuery --> purchasing
    edi -- InvoiceQuery --> invoice
    reporting -- read-only *Query --> purchasing & receiving & invoice & edi
    shipping -- PurchaseOrderQuery --> purchasing
    shipping -- GoodsReceiptQuery --> receiving
    shipping -. ShipmentConfirmed / ShipmentCancelled .-> receiving
    shipping -. Shipment events, LabelReissued .-> audit
    purchasing -. PurchaseOrderApproved .-> edi
    edi -. AsnReceived .-> receiving
    edi -. InvoiceReceivedViaEdi .-> invoice
    receiving -. GoodsReceiptPosted .-> events
    events -. GoodsReceiptPosted .-> purchasing
    invoice -. InvoiceMatched / InvoicePutOnHold .-> audit
    purchasing -. PO events .-> audit
    receiving -. GoodsReceiptPosted .-> audit
    identity -. current user .-> purchasing
```

Event flow, all handled after commit by `@ApplicationModuleListener`:

- PO approved: `PurchaseOrderApproved` -> edi builds and stores the 850.
- Goods receipt posted: `GoodsReceiptPosted` -> purchasing moves the PO to PARTIALLY_RECEIVED or RECEIVED (asynchronous; the UI may need a refresh).
- Invoice matched or held: `InvoiceMatched`, `InvoicePutOnHold`, `InvoiceApprovedForPayment`, `InvoiceRejected` -> audit.
- Inbound 856 accepted: `AsnReceived` -> receiving creates the expected receipt; `AsnProcessed` / `AsnProcessingFailed` -> edi and audit.
- Inbound 810 accepted: `InvoiceReceivedViaEdi` -> invoice creates the supplier invoice and runs the 3-way match; `EdiInvoiceProcessed` / `EdiInvoiceFailed` -> edi (message status, invoice link) and audit.
- On `AsnProcessed` / `AsnProcessingFailed` / `EdiInvoiceProcessed` / `EdiInvoiceFailed` edi also generates the outbound 997 for the inbound file.
- Portal shipment confirmed: `ShipmentConfirmed` -> receiving creates the expected receipt (source PORTAL); `ShipmentCancelled` -> receiving cancels it; both and `LabelReissued` -> audit.

## Ship confirmation flow (portal and EDI end the same way)

```mermaid
sequenceDiagram
    actor Su as Supplier (supplier1)
    actor W as Warehouse (buyer1)
    participant Sh as shipping
    participant R as receiving
    Su->>Sh: Create shipment from PO, pack cartons on a master pallet
    Su->>Sh: Confirm (lock PO, check ordered - received - in transit)
    Sh-->>R: ShipmentConfirmed (async, after commit)
    R-->>R: Expected receipt, source PORTAL (same as an inbound 856)
    Su->>Sh: Print 4x6 labels (Code128); reprint = audited reissue
    W->>R: Goods receipt pre-filled from the expected receipt
    R-->>R: Expected receipt CONFIRMED; shipment can no longer be cancelled
```

## Procure-to-Pay flow

```mermaid
sequenceDiagram
    actor B as Buyer (buyer1)
    actor A as Approver (approver1)
    actor W as Warehouse
    actor P as AP clerk
    participant S as OpenSCM
    B->>S: Create PO, submit
    A->>S: Approve (must not be the creator)
    S-->>S: Generate X12 850
    W->>S: Post goods receipt (lock PO, check over-receipt)
    S-->>S: PO -> PARTIALLY_RECEIVED / RECEIVED (async)
    P->>S: Register supplier invoice
    S-->>S: 3-way match (qty, price tolerance, supplier, currency)
    alt all lines match
        S-->>P: MATCHED
        P->>S: Approve for payment
    else variance
        S-->>P: ON_HOLD with reasons
        A->>S: Release hold or reject (comment required)
    end
```

## Design decisions

- [ADR-001: modular monolith](docs/adr/0001-modular-monolith.md): one deployable, enforced module boundaries, EDI engine and batch may be split out later.
- [ADR-002: pause PostgreSQL support](docs/adr/0002-pause-postgresql-support.md): Oracle is the primary database; dev and tests use H2 in Oracle mode.
- **Pessimistic lock for receipts, invoices and shipments**: goods receipts, shipment confirmation and invoice matching lock the PO row (`SELECT ... FOR UPDATE`) so concurrent requests cannot over-receive or over-bill. Status changes use optimistic locking with a `version`.
- **Async events with republish**: side effects run in `@ApplicationModuleListener`s after commit. Spring Modulith's event publication registry is JDBC-backed and outstanding events are republished on restart, so a crash does not lose an 850 or a PO status update.
- **Demo-user header until Keycloak**: in the dev profile the acting user comes from the `X-Demo-User` header (sent by the portal's user switcher). Real authentication (Keycloak) is not wired in yet.

## Run locally (no Docker)

Requirements: Java 21, Maven, Node.js.

```bash
# backend (dev profile, in-memory H2 in Oracle mode) on http://localhost:8081
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev,demo

# frontend on http://localhost:3000
cd frontend
npm install
npm run dev
```

The `demo` profile seeds five purchase orders (one per status DRAFT, SUBMITTED, APPROVED, PARTIALLY_RECEIVED, RECEIVED), a CONFIRMED supplier shipment for the APPROVED order (one master pallet with two mixed cartons) and its expected receipt, their goods receipts, one MATCHED and one ON_HOLD invoice (price variance), and the generated 850s. The seed uses the REST API, so audit and events behave as usual, and it is skipped if demo data already exists. Suppliers, items and plants come from the Flyway migrations. Run with `-Dspring-boot.run.profiles=dev` for an empty database. The database is in memory, so data resets on each start.

Tests: `cd backend && mvn -B verify`, `cd frontend && npm run typecheck && npm test && npm run build`.

### Demo users

Use the sidebar switcher: `buyer1`, `buyer2`, `approver1` (internal users, see everything) and `supplier1` (supplier portal user for SUP001: only SUP001's orders and shipments, read-only on POs).

### 2-minute demo script

1. As `buyer1`, create a PO (Purchasing > New) and submit it.
2. Try to approve it as `buyer1`: rejected (403, separation of duties).
3. Switch to `approver1` and approve it.
4. Open EDI messages (or the EDI section of the PO): the 850 is there; download the raw X12.
5. Receive part of the quantity (Receiving > New), then try to receive more than ordered: blocked.
6. Register an invoice for the PO (Invoices > New) with a price 10% too high: ON_HOLD with a PRICE_VARIANCE reason.
7. As `approver1`, release the hold with a comment, or register a correct invoice and see it MATCHED.
8. Switch to `supplier1`: only SUP001 orders are listed. Shipping > New shipment, pick the approved order, add a master pallet with two mixed cartons, save and confirm. Print the labels, then print one again (reissue, visible in the history).
9. As `buyer1`, open Receiving > New for that PO: the open ASN from the portal shipment pre-fills the form.

## Screenshots

Placeholders; see [docs/screenshots/README.md](docs/screenshots/README.md) for what to capture.

| | |
|---|---|
| ![Supplier dashboard](docs/screenshots/dashboard.png) | |
| ![PO list](docs/screenshots/po-list.png) | ![PO detail with 850](docs/screenshots/po-detail-approved.png) |
| ![PO approval](docs/screenshots/po-approval.png) | ![New goods receipt](docs/screenshots/receipt-new.png) |
| ![Invoice list](docs/screenshots/invoice-list.png) | ![Invoice on hold](docs/screenshots/invoice-on-hold.png) |
| ![EDI messages](docs/screenshots/edi-messages.png) | ![Japanese UI](docs/screenshots/language-switch.png) |
| ![Shipment list](docs/screenshots/shipment-list.png) | ![New shipment with master pallet](docs/screenshots/shipment-new.png) |
| ![Shipment detail with labels](docs/screenshots/shipment-detail.png) | ![4x6 shipping label](docs/screenshots/shipping-label.png) |

## AI: MCP server

`mcp-server/` is a read-only [Model Context Protocol](https://modelcontextprotocol.io) server (TypeScript, official SDK) that lets Claude desktop, VS Code or any MCP client query OpenSCM through 10 tools (purchase orders, invoices with 3-way match reasons, goods receipts, EDI messages incl. raw X12, supplier performance, summary, audit history). It only calls the REST API and never writes. Ask things like "Why is invoice 3 on hold?" or "Explain the failed 856 from today". Setup, client configs and the MCP Inspector how-to are in [mcp-server/README.md](mcp-server/README.md).

## Roadmap

- Done: X12 850 outbound, 856 ASN inbound, 810 invoice inbound, 997 functional acknowledgment outbound (in the backend `edi` module)
- Done: supplier portal ship confirmation with packing (single / mixed / master) and 4x6 Code128 labels
- Split EDI into a separate edi-engine
- Keycloak authentication
- Done: read-only MCP server (`mcp-server/`, 10 tools)
- Deploy the MCP server behind AWS Bedrock AgentCore Gateway (with authentication)
- MCP write tools (approve / reject / release hold) with explicit confirmation
- Assistant chat in the portal on top of the MCP tools

See also the [project board](https://github.com/users/Touhid3elahi/projects/1).

## 日本語

OpenSCM は購買から支払までの Procure-to-Pay と X12 EDI を扱うプラットフォームです(Spring Boot モジュラーモノリス + Next.js)。

- 発注(承認は作成者以外が実施)、入荷(過入荷防止のロック付き)、3-way マッチ(単価許容差、保留/却下)、X12 850 の自動生成、X12 856 (ASN) / 810 (請求書) の受信と X12 997 (機能確認応答) の自動返信、仕入先ポータルでの出荷確定(単品・混載・マスターパレットの梱包、過出荷防止ロック、入荷予定の自動作成、Code128 付き 4x6 インチ出荷ラベルと再発行の監査)、仕入先パフォーマンスダッシュボード(納期遵守率・充足率・請求保留率など)、ドメインイベントによる監査ログ、日本語/英語 UI。
- 起動: `cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=dev,demo`、`cd frontend && npm run dev`(Docker 不要)。`demo` プロファイルでデモデータが投入されます。
- デモユーザー: `buyer1` / `buyer2` / `approver1` / `supplier1`(仕入先 SUP001 のポータルユーザー。自社の発注・出荷のみ表示)(サイドバーで切替)。Keycloak 認証は未実装です。

> All data in this repo is dummy data. No third-party specifications or code are included.
