---
name: agent-desktop-workflow
description: "Use the project-local Vercel agent-desktop to inspect and operate requested Windows desktop applications."
---

# Desktop workflow

Use `tools/agent-desktop.ps1` from the project root. Read the version-matched
guide with `& ./tools/agent-desktop.ps1 skills get desktop`.

1. Check status and identify the specific app or window for the task.
2. Observe the target with a snapshot. Use refs from that observation and
   refresh after changes.
3. Verify the outcome with a fresh observation. Avoid acting on unrelated
   windows or closing applications the user already had open.
4. Keep screenshots and other task artifacts local. Report unavailable
   desktop capabilities accurately.

This tool controls desktop applications. Android app runtime checks still
require an Android device or emulator.
