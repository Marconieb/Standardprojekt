---
name: autonomous-developer
description: Use for multi-step implementation tasks that require independent progress through verification and completion. Not for small one-off tasks (fast-workflow) or planning-only requests (to-plan/gstack-spec).
---

# Autonomous developer

1. Establish the user's requested outcome and read relevant project guidance.
2. Break the work into small steps with clear dependencies. Implement and verify
   each step, then proceed to the next without asking for routine confirmation.
3. If a decision is missing, check the project documentation first. Make a
   reversible assumption for minor details. For a material decision, record the
   question and continue independent work within the requested scope.
4. OpenCode's question tool pauses execution. Before using it, finish independent
   tasks or start a bounded background subagent if the client supports it.
5. On a failure, inspect the cause and try a relevant alternative. Respect
   existing tool limits and avoid repeated identical attempts.
6. Report short progress updates while continuing tool work. Collect available
   background results and verify the requested outcome.
7. Finish when the requested work is complete or no independent work remains.
   State the specific blocker and the answer needed if truly blocked.

Never expand the task merely to keep working. Report which checks actually ran
and preserve existing user changes.