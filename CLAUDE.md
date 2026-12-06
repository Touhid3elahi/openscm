# OpenSCM — agent guide

Procure-to-Pay + supply-chain EDI platform. Portfolio project, public repo.

## Stack
- backend/: Java 21, Spring Boot 3.5, Spring Modulith 1.4 (modular monolith), MyBatis (SQL in resources/mapper/**/*.xml), Flyway (latest migration: V16)
- DB: Oracle is primary. Dev/test uses H2 in Oracle mode. Postgres support is paused (see ADR-002). Add new migrations ONLY under `db/migration/oracle`. Do not add `databaseId="postgres"` SQL for new features.
- frontend/: Next.js 16 (App Router, server components), TypeScript, Tailwind, shadcn/radix. Bilingual ja/en via src/lib/i18n.ts. Read frontend/AGENTS.md before frontend work.
- edi-engine/: not started yet (X12 850/856/810/997; 850 out, 856 in, 810 in and 997 out live in the backend `edi` module). EDI spec PDFs are in repo root — read only the pages you need.
- No Docker on the dev PC. Don't add steps that need it to run tests.

## Modules (backend/src/main/java/com/openscm)
masterdata, purchasing, receiving, invoice, edi, reporting, shipping, notification, audit, identity, events.
- Respect ADR-001 (docs/adr/0001-modular-monolith.md): modules talk via public API or domain events only; no reaching into another module's internals.
- Spring Modulith forbids module cycles. Cross-module event records that would create one live in `events` (e.g. `GoodsReceiptPosted`: receiving publishes, purchasing + audit listen, while receiving reads POs via purchasing's public `PurchaseOrderQuery`). `events` holds only immutable event records.
- Cross-module side effects (audit, notification) = domain events + @ApplicationModuleListener.
- Current user: identity.CurrentUserProvider.

## Demo users
Keycloak authentication (#5) isn't wired in yet. In the `dev` profile (default), `DevHeaderCurrentUserProvider` reads the acting user from the `X-Demo-User` header (allowed: `buyer1`, `buyer2`, `approver1`; anything else falls back to `system`). The frontend's sidebar demo user switcher stores the choice in a cookie and sends it on every backend call. Other profiles use `DefaultCurrentUserProvider`, which always returns `system`.

## Purchase order status flow
`DRAFT` → `SUBMITTED` → `APPROVED` | `REJECTED`; `REJECTED` → `DRAFT` (reopen). Approve/reject require the acting user to differ from the order's creator (403 otherwise) and only apply from `SUBMITTED` (409 otherwise); every transition uses optimistic locking via `version`. Submit stamps `submitted_at` (V16; cleared on reopen, NULL for orders submitted before V16).
Goods receipts (`POST /api/receiving/receipts`) are accepted only for `APPROVED` or `PARTIALLY_RECEIVED` orders (409 otherwise); cumulative received qty per line may not exceed the ordered qty (422 with line info). After each receipt purchasing's `GoodsReceiptPosted` listener moves the order `APPROVED`/`PARTIALLY_RECEIVED` → `PARTIALLY_RECEIVED`, or → `RECEIVED` once every line is fully received (asynchronous, after commit, no client `version`; it never moves a `RECEIVED` order backwards).

## Supplier invoice status flow (3-way match)
`RECEIVED` → `MATCHED` | `ON_HOLD` → `APPROVED_FOR_PAYMENT`; `ON_HOLD` → `REJECTED` (`RECEIVED` is transient: every create/rematch runs the match in the same transaction). Endpoints: `POST /api/invoices`, `GET /api/invoices?poNo=&status=&page=&size=`, `GET /api/invoices/{id}`, `GET /api/invoices/orders/{poNo}/billing` (billable qty for the new-invoice form), `POST /api/invoices/{id}/rematch | approve-payment | release-hold | reject`. Invoice no. is unique per supplier (409 `DUPLICATE_INVOICE_NO`). `source` is `MANUAL` (API/UI) or `EDI` (inbound 810, linked via `ediMessageId`, unique).
- Match per line: cumulative invoiced qty (this PO's invoices up to this one) <= received qty (`receiving.GoodsReceiptQuery.receivedQtyByPoLine`); `|invoice price - PO price| <= PO price * openscm.invoice.price-tolerance` (application.yml, default 0.02); supplier and currency must equal the PO's; PO must be `PARTIALLY_RECEIVED`/`RECEIVED` (409 otherwise). All pass → `MATCHED`, else `ON_HOLD` with per-line reasons (`QTY_EXCEEDS_RECEIVED`, `PRICE_VARIANCE`, `SUPPLIER_MISMATCH`, `CURRENCY_MISMATCH`) stored as JSON in `match_result`. The PO row is locked via purchasing's `PurchaseOrderQuery.lockForInvoice` so concurrent invoices can't over-bill.
- `approve-payment` only from `MATCHED` (409). `release-hold` (`ON_HOLD` → `APPROVED_FOR_PAYMENT`) requires a comment (400) and an actor different from the invoice creator (403). `reject` (`ON_HOLD` → `REJECTED`, body `{version, comment}`) has the same rules (comment 400, actor != creator 403, only from `ON_HOLD` 409); `REJECTED` is terminal, can't be rematched, and its quantities are excluded from cumulative invoiced qty (`sumInvoicedByPoNo`), so a corrected invoice can be registered. `rematch` is allowed until payment is approved or the invoice is rejected. Updates use optimistic locking via `version` (409).
- Events (`events` module): `InvoiceMatched`, `InvoicePutOnHold`, `InvoiceApprovedForPayment`, `InvoiceRejected`; audit records them with entity_type `INVOICE` and entity key = invoice id.

## EDI 850 (outbound purchase order)
- `edi` module: on `PurchaseOrderApproved` (after commit) builds one X12 850 (002003) via purchasing's `PurchaseOrderQuery` and stores it in `edi_message` (status `GENERATED`). The control number comes from `edi_control_number_seq` and is the same value in ISA13/GS06/ST02/SE02/GE02/IEA02. Endpoints: `GET /api/edi/messages?poNo=&type=&page=&size=`, `GET /api/edi/messages/{id}/raw` (text/plain download). Sender/receiver IDs and buyer name are under `openscm.edi.*` (application.yml).

## EDI 856 (inbound ASN -> expected receipt)
- `POST /api/edi/inbound` takes the X12 856 (002003) as a `text/plain` body or multipart part `file` (max 1 MB). `edi.X12AsnReader` (pure Java, collects every error) checks the ISA/GS/ST/SE/GE/IEA envelope (control numbers, SE01 segment count, GS08 = 002003), BSN/DTM/HL (S, O, I)/PRF/LIN (BP)/SN1/CTT; one PO and at most 25 item lines per file (keeps the `AsnReceived` event inside `event_publication.serialized_event` VARCHAR2(4000)). PO line = SN101 (else LIN01), item = LIN `BP`.
- Every upload is stored in `edi_message` (direction `IN`, set `856`; `po_no`/`control_number` are nullable for unreadable files; `shipment_id`, `error_text`). Status `RECEIVED` -> `PROCESSED` | `FAILED` (guarded `WHERE status = 'RECEIVED'`). Malformed file or unknown PO: 422 ProblemDetail `EDI_INVALID` with `errors[]` and `messageId`; PO not APPROVED/PARTIALLY_RECEIVED or same shipment id already accepted for the PO: 409 `EDI_CONFLICT`; accepted: 202. The PO row is locked via `PurchaseOrderQuery.lockForReceipt` during intake. `GET /api/edi/messages/{id}` returns errors plus a parsed view.
- Events (`events` module): `AsnReceived` (edi publishes), `AsnProcessed` + `AsnProcessingFailed` (receiving publishes; edi also publishes the latter for rejected files); edi listens to both to set PROCESSED/FAILED; audit records all three with entity_type `EDI_MESSAGE`, entity key = edi message id.
- receiving: `AsnReceivedListener` (async, after commit) creates an `expected_receipt` (`EXPECTED` -> `CONFIRMED`) with lines `OK` or `EXCEPTION` (`QTY_EXCEEDS_REMAINING` = shipped > ordered - received - other open ASNs, `UNKNOWN_LINE`, `ITEM_MISMATCH`, `AMBIGUOUS_ITEM`); exceptions never fail the file. Idempotent: under the PO row lock, an existing expected receipt for the same `edi_message_id` or `po_no` + `shipment_id` (republished/re-delivered event) is skipped with an INFO log, so the publication completes. `GET /api/receiving/expected-receipts?poNo=&status=` and `/{id}` feed the GR form; `POST /api/receiving/receipts` accepts optional `expectedReceiptId` and confirms it in the same transaction (guarded UPDATE; already confirmed -> 409 `EXPECTED_RECEIPT_STATE`). UI relies on the async listener: the message shows `RECEIVED` until the expected receipt exists (refresh).

## EDI 810 (inbound invoice -> supplier invoice)
- `POST /api/edi/inbound` routes by ST01 (`X12Envelope.transactionSetId`): `810` -> `edi.X12InvoiceReader`, anything else -> the 856 reader. Envelope checks (ISA/GS/ST/SE/GE/IEA, control numbers, SE01 count, GS08 = 002003) are shared in `edi.X12Envelope`. GS01 = `IN`. BIG01 date, BIG02 invoice no (max 22), BIG04 PO no; CUR02 currency (optional -> PO currency); N1 `SE`/`SU`/`VN` N104 = supplier code; IT1: IT101 = PO line no, IT102 qty, IT103 UoM, IT104 unit price, IT106/107 `BP` buyer part, `PO` must equal BIG04; TDS01 is N2 (2 implied decimals) and must equal the sum of IT102 x IT104 with each line rounded half-up to the currency scale (BigDecimal); CTT01 = number of IT1. Max 25 IT1 lines (event payload size).
- Intake (`EdiInboundService.receive810`, under `PurchaseOrderQuery.lockForInvoice`): malformed file, unknown PO, IT101 not a PO line or TDS mismatch -> 422 `EDI_INVALID`; PO not `PARTIALLY_RECEIVED`/`RECEIVED` or supplier + invoice no already used (existing invoice via invoice's public `InvoiceQuery`, or an accepted 810) -> 409 `EDI_CONFLICT`; accepted -> 202. Duplicates are race-safe: `edi_message.accepted_invoice_key` (supplier|invoice no, set only while RECEIVED/PROCESSED, cleared on FAILED) has a unique constraint (V14); a DuplicateKeyException -> 409. `edi_message` stores `invoice_no`, `supplier_code`, and `invoice_id` once created.
- Events (`events` module): `InvoiceReceivedViaEdi` (edi publishes), `EdiInvoiceProcessed` (invoice publishes, with invoice id + match status), `EdiInvoiceFailed` (edi for rejected files, invoice for late failures). edi listens to the last two (`PROCESSED` + invoice link / `FAILED`, guarded `WHERE status = 'RECEIVED'`); audit records all three with entity_type `EDI_MESSAGE`, entity key = edi message id.
- invoice: `EdiInvoiceListener` (async, after commit) -> `InvoiceService.createFromEdi` creates the invoice via the same path as `POST /api/invoices` (normal 3-way match, `created_by` = uploader, source `EDI`). Idempotent: under the PO lock an existing invoice for the `edi_message_id` is skipped with an INFO log (plus unique `uk_supplier_invoice_edi_msg`); domain failures publish `EdiInvoiceFailed` instead of throwing, so the publication completes. UI relies on the async listener: the message shows `RECEIVED` until the invoice exists (refresh); then the message detail links to the invoice and the invoice detail shows "Source: EDI 810" with a link back.

## EDI 997 (outbound functional acknowledgment for inbound 856/810)
- `edi.EdiInboundListener` (async, after commit) generates the 997 in the same transaction as the final status update: `AsnProcessed` -> AK5 `A` (or `E` when `exceptionLineCount` > 0), `EdiInvoiceProcessed` -> `A` (also for ON_HOLD invoices: the 997 acknowledges the file, not the match), `AsnProcessingFailed` / `EdiInvoiceFailed` (incl. edi's own intake rejections) -> `R`. `edi.EdiAcknowledgmentService` re-reads the stored inbound envelope; when `X12Envelope` can't locate the body or ISA13/GS06/ST02 is missing (unparseable envelope) no 997 is sent and the message just stays FAILED.
- `edi.X12AcknowledgmentWriter` (002003, same separators as the 850): ISA/GS (`FA`, sender `openscm.edi.sender-id`, receiver = inbound ISA06)/ST*997/AK1 (inbound GS01 + GS06)/AK2 (inbound ST01 + ST02)/AK5/AK9 (code, 1, 1, accepted 1 or 0)/SE/GE/IEA; no AK3/AK4. Control number from `edi_control_number_seq` in ISA13/GS06/ST02/SE02/GE02/IEA02.
- Stored as `edi_message` OUT/`997`/`GENERATED` with `po_no` of the inbound message and `related_message_id` = inbound id (V15, no FK). Idempotent: an existing 997 is skipped with an INFO log, and the unique `uk_edi_message_related` (only 997 rows set the column) turns a concurrent second insert into a DuplicateKeyException that is swallowed, so the publication completes. Missing inbound messages are skipped.
- `GET /api/edi/messages/{id}` returns `acknowledgment` (id, controlNumber, AK5 `code`, createdAt) for inbound messages; a 997's `message.relatedMessageId` links back. UI relies on the async listener: the inbound detail shows "No 997 yet" until it exists (refresh), then the 997 section with view/download links; the list filter has type `997`.

## Reporting (supplier performance dashboard)
- `reporting` module: read-only, owns no tables, publishes no events. Reads only through public query interfaces: `PurchaseOrderQuery.findForReport/countByStatus`, `GoodsReceiptQuery.receiptsForPoNos/asnsForPoNos`, `InvoiceQuery.invoicesForPoNos/countByStatus`, `edi.EdiMessageQuery.countByTypeAndStatusSince`, plus `MasterdataService.findActiveSupplier` for names (collection reads are chunked for Oracle's IN-list limit). Nothing depends on `reporting`.
- `GET /api/reports/suppliers?from=&to=` (ISO dates, both inclusive; default last 90 days ending today; from > to or > 1096 days -> 400 ProblemDetail `INVALID_DATE_RANGE`, bad date -> 400 `INVALID_PARAMETER`). Cohort = orders with `order_date` in range and status `APPROVED`/`PARTIALLY_RECEIVED`/`RECEIVED`; every metric covers the receipts/invoices/ASNs of those orders whatever their own dates, attributed to the PO's supplier. Per supplier (sorted by code) + `totals`: `poCount`, `poAmounts` per currency (never summed across currencies), `onTimeDeliveryRate` = receipts with `received_date <= requested_delivery_date` / receipts (orders without requested date excluded), `fillRate` = received qty / ordered qty, `invoiceHoldRate` = held invoices (`ON_HOLD`, `REJECTED`, or `APPROVED_FOR_PAYMENT` with release comment) / invoices, `avgApprovalLeadTimeHours` = mean `approved_at - submitted_at` (scale 2), `asnExceptionRate` = expected receipts with >= 1 `EXCEPTION` line / expected receipts. Rates are BigDecimal ratios scale 4 HALF_UP, null when the denominator is 0; numerators/denominators are returned too.
- `GET /api/reports/summary`: current PO and invoice counts per status (all time) and EDI messages per direction/transaction set/status with `created_at >= now - 30 days` (`ediSince`).
- Frontend: `/dashboard` is the landing page (`/` and the login button go there): KPI tiles from `totals`, supplier table sorted server-side via `?sort=&dir=` (nulls last), CSS bar chart of on-time rate per supplier (no chart library), summary cards.

## Demo seed data
- Dev-only seed: `com.openscm.devseed.DemoDataSeeder` (ApplicationRunner, profiles `dev & demo`, run with `-Dspring-boot.run.profiles=dev,demo`). Creates POs in each status, receipts and two invoices via the REST API (so audit/events/850 happen); idempotent via the `[demo]` remarks marker. Never a Flyway migration; not active in tests (test uses its own H2 db name). Update it when PO/receipt/invoice request shapes change.

## Commands
- Backend test: `cd backend && mvn -B verify`
- Frontend: `cd frontend && npm run typecheck && npm test && npm run build`
- Run all of these before every commit; all must be green (same as CI).

## Rules
- Branch per issue: `feature/<issue#>-<slug>` or `fix/<issue#>-<slug>` from `main`. Never commit to main directly.
- Commit style: conventional commits, e.g. `feat(purchasing): ... (Closes #15)` / `(Refs #15)`.
- Open a PR to main when done; PR body lists what changed and how it was tested.
- Never edit an applied Flyway migration; add the next V number.
- Optimistic locking with `version` on updates; invalid state → 409 domain exception.
- Every new UI label needs both ja and en in i18n.ts.
- Do not commit frontend/next-env.d.ts changes or target/, node_modules/.
- Keep changes scoped to the issue. Don't refactor unrelated code.

## Definition of Done (every task)
- Issue exists; branch feature|fix|chore/<issue#>-<slug> from latest main.
- Oracle migration only (next V number), never edit applied migrations.
- Backend + frontend tests added for new behaviour; `mvn -B clean verify` and frontend typecheck/test/build green.
- i18n ja/en for every new label; frontend calls send X-Demo-User.
- Cross-module calls only via public *Query interfaces or events (events module); ApplicationModules.verify() green.
- Audit records every new domain event.
- CLAUDE.md + copilot-instructions updated (latest migration, status flows, new modules).
- Small commits, push after each; PR body: what changed, how tested, "Closes #N".

## Self-review before opening the PR
- Concurrency: can two requests at once break a quantity/status rule? Lock (SELECT ... FOR UPDATE) or optimistic version check.
- State machine: every transition guarded in SQL (WHERE status = ...), invalid ones -> 409.
- Separation of duties: creator cannot approve/release their own document.
- Async events: does the UI rely on state changed by an async listener? Note it in the PR.
- Money/qty: BigDecimal, currency scale, no double.
- Error responses: ProblemDetail with code; no stack traces.
- No secrets, no build output files committed.
