---
name: matt-tdd
description: "Use when implementing test-first behavior or a focused regression test is practical."
---

# matt-tdd

Adapted for OpenCode from Matt Pocock / skills, tdd.

1. Identify the observable behavior and the public interface used to exercise it.
2. Add one focused test. Run it and confirm the intended failure.
3. Implement the smallest change that makes it pass.
4. Refactor with tests green, then repeat for the next behavior.
5. Prefer behavior over internal call counts. If a test is impractical, explain
   the limitation and use the closest meaningful verification.
