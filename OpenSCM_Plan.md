# OpenSCM — Enterprise Procure-to-Pay + Supply Chain EDI Platform

> Working name: **OpenSCM** (pore bodlano jabe)
> Owner: Touhid · Plan toiri: 2026-11-15

---

## 1. Vision

Ekta B2B platform jekhane **buyer company** ar tar **supplier**-ra PO theke payment porjonto puro cycle ek jaygay chalate pare. Duto pothhe:

- **Web portal:** choto supplier-der jonno
- **X12 EDI file + SFTP:** boro supplier-der jonno

Japan-e eta khub dorkari: manufacturing company-gulo ekhono fax, Excel ar purono EDI mishiye chalay, ar ISDN-bhittik EDI line bondho hoye jaoyay shobai notun system khujche.

---

## 2. Business flow

```
Forecast (830) → PO (850) → PO Change (860) → Supplier Ack (855)
   → ASN / Shipment (856) + Shipping Label → Goods Receipt
   → Invoice (810) → 3-way match (PO × GR × Invoice) → Payment
   → Error / Rejection (824) protita dhape
```

---

## 3. Module list

| # | Module | Ki kore |
|---|--------|---------|
| 1 | **Identity & Tenant** | Multi-tenant, user/role/permission (RBAC), internal ar vendor user alada, SSO (OIDC) |
| 2 | **Master Data** | Supplier, item, plant/warehouse, unit, price list, packaging type |
| 3 | **Purchasing** | PR → PO toiri, approval workflow, PO change/cancel, version history |
| 4 | **Supplier Portal** | Supplier PO dekhe, accept/reject kore, ship date dey, ASN ar invoice jama dey |
| 5 | **Shipping & Labels** | Packing (Single/Master/Mixed), ASN, barcode/QR label PDF, label reissue |
| 6 | **Receiving** | Goods receipt, ASN-er shathe milano, kom-beshi ba damage record |
| 7 | **Invoice & Matching** | 3-way match, mismatch-er exception queue, approval |
| 8 | **EDI Engine** | X12 parse/generate (850/855/856/810/830/860/824), validation, mapping, trading partner config |
| 9 | **Integration Hub** | SFTP mailbox (send/receive), REST API, webhook, retry, dead-letter |
| 10 | **Batch / Scheduler** | Job dependency, schedule, rerun, job history |
| 11 | **Audit & Compliance** | Protita change-er audit log, file archive, access log |
| 12 | **Notification** | Email, in-app notification, Slack/Teams |
| 13 | **Reporting / Dashboard** | KPI: on-time delivery, supplier score, EDI error rate, CSV/Excel export |
| 14 | **AI Assist** (porer dhape) | PDF/fax PO theke data tola, EDI error-er karon bujhano, delivery deri-r agam shotorkota |

---

## 4. Architecture

**Modular monolith diye shuru, porে dorkar hole microservice.**
Prothom theke alada service hobe shudhu **EDI Engine** ar **Batch**, karon egulor scaling ar failure behavior alada.

```
[Next.js Web (Buyer + Supplier portal)]
            │ REST/JSON (OpenAPI)
[API Gateway / Spring Security (JWT, RBAC)]
            │
[Spring Boot Modular Monolith]
  ├─ identity  ├─ masterdata  ├─ purchasing
  ├─ shipping  ├─ receiving   ├─ invoice
  └─ notification … (protita module-er nijer package + DB schema)
            │ domain events
[Message Broker: Kafka ba RabbitMQ]
            │
[EDI Engine service]   [Batch/Scheduler service]   [Integration (SFTP)]
            │
[PostgreSQL]  [Redis]  [S3 (file/PDF archive)]  [OpenSearch (log/search)]
```

---

## 5. Tech stack

| Layer | Tech |
|-------|------|
| Backend | Java 21 + Spring Boot 3, Spring Security, Spring Batch, MyBatis ba JPA |
| Frontend | Next.js + TypeScript, TanStack Table, shadcn/ui |
| DB | PostgreSQL (Flyway migration), Redis |
| Messaging | Kafka (ba shuru-te RabbitMQ) |
| File | S3 / MinIO, SFTP (local test-e Apache MINA SSHD) |
| PDF / label | JasperReports ba OpenPDF, ZXing (barcode) |
| Auth | Keycloak (OIDC, SSO, multi-tenant) |
| Infra | Docker Compose (local), AWS: ECS/EKS, RDS, S3, Secrets Manager |
| CI/CD | GitHub Actions, Testcontainers |
| Observability | OpenTelemetry, Prometheus, Grafana |
| Docs | OpenAPI/Swagger, ADR (Architecture Decision Record) |

---

## 6. Ja ke "formidable" (enterprise-grade) banabe

- **Multi-tenancy:** ek system-e onek buyer company; ek tenant-er data arekta-y jabe na
- **RBAC + data scope:** vendor user shudhu nijer data dekhbe
- **Idempotency ar retry:** ek-i EDI file du-bar ashleo duplicate PO hobe na
- **Audit trail:** ke kokhon ki bodlalo; original EDI file archive-e thakbe
- **Workflow / approval:** amount onujayi approval-er dhap
- **Observability:** protita EDI file-er journey trace kora jabe
- **i18n:** Japanese ar English, JST timezone
- **Test:** unit, integration (Testcontainers), EDI sample file diye contract test

---

## 7. Phase plan

| Phase | Shomoy (aprox.) | Ki hobe |
|-------|----------------|---------|
| **0. Foundation** | 1–2 shoptaho | Repo, Docker Compose, Spring Boot skeleton, Next.js, Keycloak login, CI |
| **1. MVP core** | 3–4 shoptaho | Master data, PO toiri/approval, supplier portal-e PO accept, audit log |
| **2. Shipping** | 2–3 shoptaho | ASN, packing (Single/Master/Mixed), label PDF, label reissue, CSV export |
| **3. EDI Engine** | 3–4 shoptaho | X12 850/856/810 parse/generate, SFTP send/receive, 824 error, job scheduler |
| **4. Invoice** | 2 shoptaho | Invoice, 3-way match, exception queue |
| **5. Production-grade** | 2–3 shoptaho | AWS deploy, monitoring, load test, documentation |
| **6. AI + extras** | cholte thakbe | PDF PO extraction, dashboard, 830/860 |

**Phase 2 shesh holei (~2 mash) interview-e dekhanor moto demo ready.** Puro project: 4–5 mash-er side project.

---

## 8. Shuru korar age je 3-ta jinish thik korte hobe

- [ ] **Frontend:** Next.js (recommended) na Thymeleaf?
- [ ] **ORM:** MyBatis (Japan-e beshi chole) na JPA?
- [ ] **Public naki private repo?** Public korle shudhu generic domain, dummy data ar nijer code — kono ager company-r code ba spec na.

---

## 9. Porer step

Phase 0: repo structure, Docker Compose, ar prothom ADR document.
