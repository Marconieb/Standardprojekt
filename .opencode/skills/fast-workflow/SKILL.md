---
name: fast-workflow
description: Use for small or routine workspace tasks to choose a focused, efficient verification path. Not for multi-step features (autonomous-developer) or symbol searches (code-graph).
---

# Fast workflow

1. Read the relevant part of AGENTS.md, README.md and docs/decisions.md.
   Consult docs/app-spec.md for product behavior.
2. Inspect the affected implementation and existing tests. Keep changes focused.
   Locate symbols, usages and impact first via the code graph
   (`python tools/code_graph.py <Symbol>`, skill `code-graph`) and read only
   the listed files/sections - grep/full reads only for graph blind spots.
3. Bundle independent reads where useful. Check each result and sequence dependent work.
4. Choose the narrowest relevant check. Inspect existing scripts before running them.
   Prefer local tests for local changes; request external checks only when relevant.
5. Check whether the Android toolchain is available before running Gradle.
   Report unavailable checks and their limitations accurately.
6. Delegate only when independent work benefits from a separate agent.
7. Summarize changes, checks actually run and remaining limitations.