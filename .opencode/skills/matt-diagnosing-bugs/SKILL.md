---
name: matt-diagnosing-bugs
description: "Use for difficult bugs or performance regressions needing a reproducible diagnosis."
---

# matt-diagnosing-bugs

Adapted for OpenCode from Matt Pocock / skills, diagnosing-bugs.

1. Establish a repeatable, narrow signal for the reported problem.
2. Reproduce and minimize the case. Note environmental conditions.
3. Rank hypotheses and use focused observations to distinguish them.
4. Fix the evidenced cause and add a regression test where practical.
5. Rerun the original reproduction and remove temporary diagnostics.
6. Report uncertainty if the failure could not be reproduced.
