---
name: interface-design
description: "Design or improve polished Android app and website interfaces with intentional visual direction, accessible interaction and verified layouts."
---

# Interface Design

Design for the actual product, audience and task. The workflow draws on
Anthropic's frontend-design guidance and adapts it to web and native Android.

## Understand

1. Read the brief, existing screens, design tokens and relevant project rules.
2. Identify the primary user task, content hierarchy, constraints and states.
3. Keep the existing identity when it serves the brief. For a new identity,
   choose a concrete visual direction grounded in the subject.

## Design

1. Sketch the screen structure and primary action. Consider navigation,
   empty, loading, error, disabled and success states.
2. Define a small token set for color roles, typography, spacing, shape and
   elevation. Explain the choices briefly.
3. Use hierarchy, alignment and whitespace to guide attention. Avoid repeated
   cards or decoration without a clear purpose.
4. Choose appropriate imagery and iconography. Use real content where possible.
5. Check contrast, text scaling, focus, touch targets and meaningful labels.
   Respect reduced-motion preferences and use motion to clarify changes.

## Implement

- Web: use semantic elements, keyboard navigation and responsive layouts.
  Check narrow and wide viewports, long text and form feedback.
- Android: follow existing Compose and Material conventions, handle insets,
  use scalable text and accessible semantics, and preview important states.
- Reuse components and tokens where they improve consistency. Keep interactions
  functional and avoid introducing a new design system for a small fix.

## Critique

Inspect rendered screens when tools are available. For web use the
`agent-browser-workflow` skill; for desktop apps use `agent-desktop-workflow`
when appropriate. Native Android requires an emulator or device for runtime
verification. Check clipping, hierarchy, contrast, state transitions and
keyboard or touch interaction. Fix observed issues and recheck. State clearly
when visual verification was unavailable.

For substantial design changes, also read "references/design-review.md".
