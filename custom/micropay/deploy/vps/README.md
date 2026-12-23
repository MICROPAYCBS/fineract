<!--
Copyright (c) 2026 Micropay. All rights reserved. Proprietary and confidential; see LICENSE.
-->

# Micropay on a single VPS

These files run the whole Micropay stack on one Ubuntu 24.04 server with Docker Compose, behind NGINX on the host and a Let's Encrypt certificate:

- PostgreSQL for Fineract
- PostgreSQL for the fraud engine
- Kafka
- Fineract with the Micropay modules
- the fraud engine
- the staff app

The step-by-step guide is in the Micropay docs: **Developers › Installation › Run Micropay on a single VPS** (`documentation/content/docs/developers/installation/single-vps.mdx`).

| File | What it is |
|---|---|
| `compose.yml` | The stack. Only `127.0.0.1` ports are published; NGINX on the host is the only public entry |
| `.env.example` | Settings and secrets to fill in; copy to `.env` (never commit it) |
| `postgres/01-fineract-default.sql` | Creates the default tenant's database on the first start |
| `nginx/micropay-bootstrap.conf` | NGINX site used only while the first certificate is issued |
| `nginx/micropay.conf` | The NGINX site: HTTPS, the staff app, and `/fineract-provider/` limited to the staff app |
| `backup.sh` | Nightly `pg_dump` of the three databases plus Fineract's documents |

Images it expects (built on a build machine, not on the server):

| Image | Build |
|---|---|
| `fineract-custom:latest` | `./gradlew :custom:docker:jibDockerBuild` |
| `micropay-fraud-engine:latest` | `./gradlew :custom:micropay:fraud:engine:bootJar -x test`, then `docker build -t micropay-fraud-engine:latest custom/micropay/fraud/engine` |
| `micropay-web:latest` | In mifos-web-next: `docker build -f apps/web/Dockerfile -t micropay-web:latest .` |

*Assumption — to be confirmed by compliance/management:* the setup is meant for a test or demonstration server. A server with real customers also needs the production and data protection checklists in the docs.
