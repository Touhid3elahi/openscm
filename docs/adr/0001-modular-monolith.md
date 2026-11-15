# ADR-0001: Start as a modular monolith, split out only EDI Engine and Batch

- Status: Accepted
- Date: 2026-11-15
- Issue: #7

## Context

OpenSCM covers a full Procure-to-Pay cycle: master data, purchasing, supplier portal,
shipping/labels, receiving, invoice matching, notification and audit — plus an X12 EDI
exchange with suppliers over SFTP.

Constraints:

- **One developer.** Every extra deployable means its own pipeline, config, monitoring
  and failure handling.
- **The domain is still being discovered.** Where the boundaries between purchasing,
  shipping and invoice really lie will become clear only after the first flows run end to end.
  Wrong service boundaries are expensive to move; wrong package boundaries are cheap.
- **Most flows are transactional.** Approving a PO, receiving goods against an ASN and
  3-way matching need consistent data. Across microservices this needs sagas or outbox
  patterns from day one.
- **EDI processing is different.** It is file- and batch-driven, depends on external
  mailboxes (SFTP), has bursty load (supplier files arrive in batches) and must not take
  the web UI down when a partner sends a broken file.

## Decision

1. **The business core is one Spring Boot application, a modular monolith.**
   Each business area is a top-level package under `com.openscm`:
   `identity`, `masterdata`, `purchasing`, `shipping`, `receiving`, `invoice`,
   `notification`, `audit`.
2. **Module boundaries are enforced in tests, not just by convention.**
   Spring Modulith's `ApplicationModules.verify()` (`ModularityTests`) fails the build
   if one module reaches into another module's internals.
   Modules talk through each module's public API or through domain events.
3. **One database, one schema per module (logically).** Tables are owned by one module;
   other modules do not join across ownership lines. This keeps a later split possible.
4. **Two parts run as separate services from the start:**
   - **EDI Engine** — X12 parse/generate (850/855/856/810/824), validation, mapping.
   - **Batch / Scheduler** — SFTP send/receive, retries, job history.

   They exchange data with the core through a message broker (domain events), not
   through shared tables.

## Alternatives considered

| Option | Why not (now) |
|---|---|
| Microservices per module from day one | Too much operational load for one developer; distributed transactions for PO/ASN/invoice flows before the domain is understood; boundaries likely wrong. |
| Classic layered monolith (controller/service/repository packages) | No business boundaries, so the code turns into a "big ball of mud" and cannot be split later. |
| Everything in one deployable, including EDI | A large or malformed EDI batch would compete with the web UI for CPU, memory and DB connections; EDI needs independent scaling and restart. |

## Consequences

**Positive**

- One build, one deploy, one transaction boundary for the core flows — fast to develop and debug.
- Boundaries are visible and tested, so modules can be extracted later
  (e.g. `invoice` if invoice volume grows) without a rewrite.
- EDI failures and load spikes are isolated from the user-facing system.

**Negative / risks**

- The core scales as one unit. Acceptable at this scale; revisit when one module's load differs strongly.
- Module discipline depends on `ModularityTests` staying green — it must run in CI (#6).
- Events between the core and EDI Engine mean eventual consistency at that boundary;
  idempotency (same EDI file twice must not create a duplicate PO) is required (planned for Phase 3).

## Revisit when

- One module needs to scale or deploy independently of the others, or
- a second team starts working on the codebase.
