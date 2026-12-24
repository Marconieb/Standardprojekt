---
name: gstack-review
description: "Use for a pre-merge review of code changes for correctness and regressions."
---

# gstack-review

Adapted for OpenCode from Garry Tan / gstack, review.

1. Establish the diff and the requested behavior. Read affected callers and tests.
2. Check for concrete correctness issues, regressions, lifecycle mistakes and data loss.
3. Separate confirmed findings from uncertain observations.
4. Report findings by severity with file, line, impact and a suggested correction.
5. For review-only requests, leave files unchanged. Report when no findings remain.
