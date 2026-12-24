---
name: pstack-independent-progress
description: "Use when a task is blocked on a minor decision or can progress through independent work."
---

# pstack-independent-progress

Adapted for OpenCode from Cursor pstack, principle-never-block-on-the-human and principle-prove-it-works.

1. Check existing documentation and code for an answer.
2. Make a reasonable reversible choice for minor details and record assumptions.
3. For material decisions, formulate a brief question and continue independent
   work already within scope. The OpenCode question tool pauses execution.
4. Verify actual behavior with focused tests or direct inspection.
5. Stop at a real blocker when no independent authorized work remains.
