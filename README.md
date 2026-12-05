# OpenSCM

[![CI](https://github.com/Touhid3elahi/openscm/actions/workflows/ci.yml/badge.svg)](https://github.com/Touhid3elahi/openscm/actions/workflows/ci.yml)

Procure-to-Pay + Supply Chain EDI platform (portfolio project).

Buyer and suppliers run the full cycle in one place — Forecast → PO → ASN/Label → Goods Receipt → Invoice → 3-way Match → Payment — via a web portal or X12 EDI over SFTP.

## Tech stack
Java 21 · Spring Boot 3 · Next.js + TypeScript · PostgreSQL · Redis · Kafka · Keycloak · S3/MinIO · Docker · AWS · GitHub Actions

## Repository layout
| Folder | Contents |
|---|---|
| `backend/` | Spring Boot modular monolith |
| `frontend/` | Next.js buyer + supplier portal |
| `edi-engine/` | X12 parse/generate service (850/855/856/810/824) |
| `infra/` | Docker Compose, Keycloak realm, IaC |
| `docs/adr/` | Architecture Decision Records |

## Demo users

Keycloak authentication (#5) isn't wired in yet. Until then, the portal's sidebar has a
demo user switcher (`buyer1` / `buyer2` / `approver1`) so you can exercise rules that
depend on "who is acting", such as a purchase order's approver needing to be different
from its creator. The chosen user is stored in a cookie and sent as an `X-Demo-User`
header on every backend request.

## Roadmap
See [Milestones](../../milestones) and the [project board](https://github.com/users/Touhid3elahi/projects/1).

> All data in this repo is dummy data. No third-party specifications or code are included.
