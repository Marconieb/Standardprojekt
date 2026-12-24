# Design review

## Brief

Write a short brief for substantial changes.

- Audience and primary task
- Content and information hierarchy
- Existing identity and constraints
- Intended visual direction and one distinguishing detail
- Acceptance criteria for the main interaction

## Visual system

Define semantic color roles, a type scale, spacing and shape tokens. Check
contrast in actual foreground/background pairs. For web text, WCAG 2.2
criterion 1.4.3 gives 4.5:1 for normal text and 3:1 for large text, with
specified exceptions. See the [W3C explanation](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html).

## Review the rendered result

1. Inspect the main flow at a narrow and a wide viewport or window size.
2. Check long labels, empty content, loading, errors, disabled and success states.
3. Check keyboard focus on web and accessible semantics and text scaling on
   Android. Test touch targets and system insets in the native UI.
4. Compare the rendered result with the brief. Identify the most important
   issue, correct it and inspect again.
5. Record what was actually inspected and any unverified states.

Android guidance covers [Compose accessibility](https://developer.android.com/develop/ui/compose/accessibility)
and [adaptive layouts](https://developer.android.com/develop/ui/compose/layouts/adaptive/get-started-with-adaptive-apps).
