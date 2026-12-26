# V1.6.1 — Batch 01 Development

Scope: common ADE/Club shell, public read-only portal, club directory and club showcases. No social network, student accounts, likes or messaging. Grafana remains V1.7.

- Shared responsive navigation with native details/summary; CSP script-src none retained.
- Dedicated role-specific pages and KPIs from authorized data.
- Logo and cover go through ADE moderation, JPEG/PNG re-encoding, one pending and one approved image per kind/club. Replacement retains current approved image until approval.
- Additive Flyway V6 migration; no destructive changes. Monogram fallback without image.
- ADE club information edit and draft event editing only before any resource request exists.
- README captures are historical V1.6; new Chromium captures are linked from the V1.6.1 CI run.
- Batch 02 and Batch 03 CI acceptance completed; see [test evidence](frontend-testing-v1.6.1.md).

## V1.6.1 release notes

- Added responsive role-specific navigation, public club directory and profiles, moderated logo/cover and event draft editing.
- Hardened image decoding and concurrent replacement; retained CSRF, RBAC and public privacy boundaries.
- Added real Chromium multipart, moderation, responsive and structural accessibility tests; backup verification covers club visuals.
- Upgrade: back up both databases before starting the new images; Flyway applies additive V6 migration. Do not delete persistent volumes. Rollback requires a tested restore of the pre-upgrade backup if schema compatibility is uncertain.
- Pilot only: no institutional production approval, full WCAG audit or independent penetration test.

## Final acceptance gates

- [x] Batch 03 functional, security and Data CI on 62607e5.
- [x] README status and release notes updated.
- [ ] CI on final documentation head.
- [ ] Human visual acceptance and merge.
- [ ] Publish release after merge.
