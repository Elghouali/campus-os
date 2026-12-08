# Campus Data Platform — V1.6 pilot

The first independently deployable module in the monorepo. Prometheus stores real metrics; a small read-only Python data API and server-rendered dashboard expose allowlisted snapshots. Python is a deliberate low-overhead first implementation, not a final commitment to the earlier Angular/Spring UI proposal.

## Start

Add distinct random 32-character alphanumeric METRICS_PASSWORD and DATA_ADMIN_PASSWORD to your existing local .env. Keep all Campus credentials unchanged.

```sh
docker compose -f compose.yaml -f compose.data.yaml config --quiet
docker compose -f compose.yaml -f compose.data.yaml up -d --build
```

Open http://localhost:8090 and authenticate as data-admin with DATA_ADMIN_PASSWORD. Campus remains on its existing WEB_PORT. Prometheus and both management ports are internal, not published. The metrics-only Basic account is distinct from club/ADE and the Inventory write account. Plain HTTP is for local demo only; do not expose publicly.

Metrics include JVM CPU, memory, threads, HTTP rate/latency/errors, active connection pool and app container CPU/memory from cgroup v2. Unsupported cgroup layouts or missing scrapes show No data; rates need several scrapes. The pilot does not measure host-wide disk/network or PostgreSQL internal locks. Retention is capped at 7 days or 512 MB, whichever comes first; Prometheus compaction/WAL may add overhead. No business database access. No Docker socket or privileged mounts.

## Roadmap

V1.7: time-range explorer, host/database exporters with minimum privileges, charts, alert rules. V1.8: OpenTelemetry logs and traces, correlation IDs. V1.9: transactional outbox business events, validated schemas, ClickHouse analytics storage and quality checks. V2: data explorer, business KPIs, optional streaming and distributed processing if justified by load. Multi-tenant isolation and production TLS/authentication are future work.

The Campus base Compose is independent and does not require monitoring credentials. Stop optional services with `docker compose -f compose.yaml -f compose.data.yaml stop data-api prometheus`. This leaves Campus running; do not use down --volumes against existing data. A failed monitoring stack must not block reservation processing.

CI adds unit/HTTP checks, real Prometheus scraping and a failure-isolation smoke test. The pilot is not a production-ready BDaaS yet.

The Data API alone joins a separate edge bridge to support its loopback-only host port. Prometheus stays on internal networks; neither its port nor management ports are published. The API edge network is not a production egress firewall; apply outbound restrictions for production.

Audit hardening: upstream HTTP rejects redirects and ignores ambient proxy configuration. Ambiguous metric series fail closed rather than silently selecting a sample. Scrape availability is not business health. CI verifies credential isolation at both management endpoints and runs a full reservation workflow after monitoring is stopped. Production still requires named accounts, TLS, rate limits, egress restrictions and dependency review.
