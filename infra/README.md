# infra

Local infrastructure for OpenSCM (issue #2).

## Start
```bash
cd infra
cp .env.example .env      # Windows: copy .env.example .env
docker compose up -d
docker compose ps         # all services should be "healthy"
```

## Services
| Service | URL / Port | Purpose |
|---|---|---|
| PostgreSQL | localhost:5432 | Main database |
| Redis | localhost:6379 | Cache |
| Keycloak | http://localhost:8180 | Login / SSO (admin user from `.env`) |
| MinIO | http://localhost:9001 (console), :9000 (API) | S3-compatible storage for EDI files and PDFs |
| SFTP | localhost:2222 | Test supplier EDI mailbox (`inbound/`, `outbound/`, `archive/`) |

## Stop
```bash
docker compose down        # keep data
docker compose down -v     # delete all data
```
