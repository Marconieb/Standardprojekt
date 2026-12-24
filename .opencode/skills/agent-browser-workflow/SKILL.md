---
name: agent-browser-workflow
description: "Use the project-local Vercel agent-browser for website interaction, responsive checks and visual verification."
---

# Browser workflow

Use `tools/agent-browser.ps1` from the project root. It invokes the pinned
project-local CLI. Read the installed guide with
`& ./tools/agent-browser.ps1 skills get core` before first use.

1. Choose a unique session name for the task and pass `--session <name>` on
   each invocation.
2. Open the requested page and take a snapshot. Use refs from the latest
   snapshot and refresh after navigation or UI changes.
3. Verify the resulting state. Capture screenshots only when useful and keep
   task artifacts in `tools/agent-tools/artifacts/`.
4. Close only your own session after the task.

The wrapper uses the locally installed Chrome for Testing when present.
If the browser cannot start, report the error and check the installation
instructions in `docs/agent-tools.md`.
