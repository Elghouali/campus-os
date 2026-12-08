# Second audit — pilot release gate (8 December 2026)

Scope: reviewed Compose networks and runtime configuration, CI permissions and actions, account handover, image upload and moderation, inventory authentication/client timeouts, reservation recovery and Python API. This is a targeted engineering review, not an independent pentest, complete ASVS assessment, or authorization for production.

| ID | Severity | Observation | Remediation / verification |
|---|---|---|---|
| A2-01 | High | Earlier Trivy gate covered only application images; third-party database and monitoring images were outside scope. | Include the PostgreSQL and (when present) Prometheus runtime images, fail closed on findings or missing reports. New CI evidence pending. |
| A2-02 | High | Java services used non-root users but retained writable root filesystems and default capability configuration. | Read-only rootfs, /tmp tmpfs, drop all capabilities and no-new-privileges; check actual Docker inspect flags and run full functional suite. |
| A2-03 | Medium | CI actions referenced movable major tags and checkout credentials persisted in functional jobs. | Pin the resolved v4 commit SHAs, disable persisted credentials. |
| A2-04 | High | main is unprotected; no rulesets observed. | Owner must configure protected main, PR-only merge, required CI checks, no force push/deletion and review policy. Connector has no branch protection write action. |
| A2-05 | High | PostgreSQL initialization identity is also used by the applications; interservice Basic credentials travel on Docker HTTP. | Local fictional-data pilot only. Separate migration/runtime roles, least privilege and TLS/secret lifecycle before institutional deployment; major change requires explicit design review. |
| A2-06 | High | No comprehensive SAST/DAST, threat model or independent penetration test. | Required before production; do not claim full security validation from Trivy. |
| A2-07 | Medium | Bounded individual upload sizes, but no institution-wide storage quotas and no production rate limiter. | Resource quotas, rate limits, abuse tests and retention policy before real usage. |
| A2-08 | Medium | API repository metadata reported public visibility despite earlier private assumption. | Owner verify visibility; no change made. Keep real data, credentials and sensitive operational documentation out of the repository. |
| A2-09 | Medium | README and screenshots on main diverged from the feature branch. | Incorporate exact main documentation into both feature branches without merging application code into main. |

No ignored vulnerability flags or scanner severity reductions. Previous successful scans remain historical evidence only. Newly scanned third-party images may surface unpatched findings; investigate before merge. Both PRs stay draft until user approval and review of the new CI results. Residence and Finance remain deferred.

Prometheus receives equivalent runtime restrictions in the optional Data overlay; its named TSDB volume remains writable. The Data workflow is triggered by base Compose and Dockerfile changes as well. Runtime acceptance and image findings must be checked on the new commit.

## Follow-up findings and remediation (8 December)
- Scan reports: 0 findings in application images, 100 in Debian PostgreSQL runtime and 110 in old Prometheus runtime (package/binary findings, not unique CVEs). Replace PostgreSQL 16 Debian with 16 Alpine while retaining the major version; migrate any existing persistent data via a tested logical dump/restore into fresh volumes (do not reuse glibc-initialized clusters across libc variants). CI uses new volumes. Update Prometheus to upstream stable v3.16.0, published November 5. New scans must pass without ignored findings.
- Maven Central HTTP 429: use shared locked BuildKit Maven cache and bounded retries for HTTP 429 only. Fail other build errors immediately.
- Prometheus Compose environment-backed secrets are incompatible with read-only rootfs in the current Compose version. Keep the existing secret mechanism and drop read_only for Prometheus only; cap_drop and no-new-privileges remain enabled. Revisit file-backed secrets and read-only rootfs before production.

## Residual image findings
The Alpine migration reduced PostgreSQL findings from 100 to 26, all attributed to the Go standard library embedded in gosu. Gosu upstream release 1.20 is built with Go 1.24.6. Preserve the official PostgreSQL image/entrypoint, rebuild the identical upstream gosu source at commit 29b939aa5bd4dc588af765b8248f6e39150d2565 using Go 1.27.3 and Go module verification, and rescan the actual derived runtime. No binary is hidden or excluded. Validate initialization, privilege drop, transactions and dump/restore. Prometheus v3.16.0 still contains x/net v0.61.0; stable v3.13.6 (published December 3) declares v0.62.0 in go.mod. Use this patched branch and revalidate; preserve existing TSDB data via backup and compatibility checks before a version downgrade. For local fictional metrics only, a fresh TSDB volume is an alternative. New findings and full CI evidence remain pending.

## Published image correction
The plain Docker Hub v3.13.6 tag is absent (manifest unknown). Use the official Prometheus GHCR v3.13.6-distroless manifest pinned to sha256:57bdac72f9ca61ef5743d97f34cd354dd2b6f8a3e4894b06ac1877c9d32ad211, verified against https://github.com/prometheus/prometheus/pkgs/container/prometheus/ on December 8. Both Compose and the strict security scanner use the exact same immutable image. No shell is required by the current Prometheus configuration. Verify startup, scraping, API and image scan in CI. PostgreSQL derived image scan already reported zero HIGH/CRITICAL in V1.5.
