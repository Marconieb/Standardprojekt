---
name: playlistsync-regression-check
description: Use when changing PlaylistSync local state, manual sync behavior, playlist persistence or SAF file handling and when reviewing related regressions.
---

# PlaylistSync regression check

## Scope

Check affected local behavior against the specification and decisions.
Use existing test fixtures and fake repositories where possible.

## Procedure

1. Identify the changed contract, callers, state owner and persisted data.
2. Select relevant cases from the checklist below. Add focused tests for
   changed behavior using the existing test framework.
3. Check success, failure and cancellation paths. Check repeated operations
   and partial writes where relevant.
4. Run the narrowest available tests. If the Android toolchain is missing,
   state which checks remain unverified.
5. Review the diff for unintended changes and report concrete findings.

## Checklist

- Startup does not trigger a playlist sync without a user action.
- Repeating an update does not create duplicate local entries.
- A partial or failed update preserves existing user data.
- Missing metadata has a predictable representation.
- SAF operations handle unavailable documents and write failures.
- Persisted state remains readable after an interrupted operation.
- UI state reflects progress, errors and completion consistently.

Select applicable cases only. Use local fixtures; external service behavior
requires separate verification when relevant.