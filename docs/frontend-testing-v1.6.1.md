# V1.6.1 — Batch 03 test plan and evidence

Previous head ae09ff0: 24 Java tests, 7 Python tests, all 4 CI jobs successful, five runtime scans zero HIGH/CRITICAL. This batch extends real browser tests with event draft edit, event photo upload and ADE moderation, public gallery, logo/cover upload and approval, unpublished visual 404, two concurrent real HTTP replacements and atomic approved-image swap. Public directory/event pages get desktop/mobile captures, keyboard search, basic language/landmark/heading/form-label/image-alt/current-nav checks. These are structural checks, not a complete WCAG audit.

Backup round-trip is moved after browser fixtures and now includes the populated campus_club_visual table (18 tables total). Existing lifecycle, security, metrics, performance and offline tests retained. CI on this commit must pass before Batch 03 is closed. Batch 04 and local human acceptance remain pending. No merge without owner approval.
