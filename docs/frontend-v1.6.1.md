# V1.6.1 — Batch 01 Development

Scope: common ADE/Club shell, public read-only portal, club directory and club showcases. No social network, student accounts, likes or messaging. Grafana remains V1.7.

- Shared responsive navigation with native details/summary; CSP script-src none retained.
- Dedicated role-specific pages and KPIs from authorized data.
- Logo and cover go through ADE moderation, JPEG/PNG re-encoding, one pending and one approved image per kind/club. Replacement retains current approved image until approval.
- Additive Flyway V6 migration; no destructive changes. Monogram fallback without image.
- ADE club information edit and draft event editing only before any resource request exists.
- Old README captures remain historical until Batch 04.
- Batch 02: security review; Batch 03: full testing, browser and accessibility; Batch 04: documentation, local acceptance and release. No merge without owner approval.
