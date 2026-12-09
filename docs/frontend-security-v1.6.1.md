# V1.6.1 — Batch 02 security review

Scope: new public directory, club showcases, workspace routes, draft editing and image upload/moderation. Local demo only.

## Reviewed
- GET-only public allowlist, role-specific /club/** and /ade/**, deny-all fallback, CSRF, CSP (no scripts, same-origin images), session revocation.
- Public visual queries require approved image and published club; gallery additionally requires visible published event and confirmed resource allocation when needed.
- Pending visual replacement creates a fresh ID; approval swaps the previous approved image in a club-locked transaction. Stale moderation cannot approve different bytes.
- Parameterized SQL and escaped Thymeleaf text; CSV export uses only fixed module/status aggregates.
- Draft editing requires ownership, DRAFT state, valid slot, and absence of resource request; event lock serializes against request creation.

## Hardening in this batch
- Shared two-permit raster decoder across event media and club visuals, overload responds 429. JPEG/PNG only, bounded input and dimensions, JPEG re-encode strips source metadata, bounded output. In-memory image cache and explicit stream/graphics/image cleanup.
- Decode before opening write transaction; verify ownership again under lock before saving. Draft edit now locks club as well as event to serialize handover.
- Added HTTP/service regression coverage for CSRF, role denial, pending privacy, approved JPEG headers, stale replacement ID, preservation of previous approved image, unpublished club, invalid input.

## Remaining gates
CI results for this change pending. Real multipart browser acceptance, comprehensive browser/accessibility tests and final documentation in Batch 03/04. Existing pilot limits remain: no production TLS/identity or secret vault, no distributed rate limits or total storage quotas, no independent pentest or comprehensive SAST/DAST. Two decoder permits are a local resource safeguard, not a full abuse-prevention system. No merge or deployment before owner acceptance.
