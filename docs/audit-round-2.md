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
