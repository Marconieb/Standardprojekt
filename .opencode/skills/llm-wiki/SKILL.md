---
name: llm-wiki
description: "Use to ingest a named project source, answer questions from the Second Brain, or check wiki consistency."
---

# Second Brain

Read `docs/wiki/README.md` and start at `docs/wiki/index.md`. This workflow
adapts Andrej Karpathy's LLM Wiki pattern to the existing project documents.

## Ingest

1. Read the source identified by the user. Record its path, origin and date.
2. Compare relevant wiki pages and authoritative decisions. Mark contradictions.
3. Update concise derived pages with source links and a review date.
4. Update the index and append a short log entry. Preserve source files.

## Query

1. Read the index and relevant pages only.
2. Check important claims against source documents or current code.
3. Answer with source paths and label uncertainty. Save durable synthesis only
   when requested or clearly useful for the current task.

## Lint and handoff

Run `tools/brain-check.ps1` for local link and index checks. Review relevant
pages for contradictions and stale claims. Record meaningful changes in the log.
For long tasks, put the goal, evidence and next step in `docs/wiki/handoffs/`.
