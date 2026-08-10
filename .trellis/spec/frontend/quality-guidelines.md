# Quality Guidelines

> Code quality standards for frontend development.

---

## Overview

<!--
Document your project's quality standards here.

Questions to answer:
- What patterns are forbidden?
- What linting rules do you enforce?
- What are your testing requirements?
- What code review standards apply?
-->

## Responsive Navigation Contract

## Email Alert Settings Contract

- The Email Alerts route is an administrator configuration client for
  `bms.email.get`, `bms.email.save`, `bms.email.test`, and `bms.email.status`.
- Password input is write-only: load must show only `passwordConfigured`; a
  blank save preserves the server-side password.
- The page offers a test-email action and renders only server-supported event
  categories: high resistance, high temperature, low/high voltage, and
  missing/stale data. It must not imply that deferred string/TC, communication,
  or system events are deliverable.
- Display delivery history as returned by the server and render redacted errors
  without exposing SMTP credentials or transport transcripts.
- Run `npm run check` and `npm run build` after changing this route.

## Platform Readiness Contract

### Scope / Trigger

This contract applies to startup requests that depend on the PostgreSQL-backed
platform authentication service.

### Contracts

- Root layout starts the typed `platformReadiness` monitor after mount and
  clears its retry timer on destroy. It probes `platformReady` with bounded
  backoff and does not log expected startup failures.
- Login visibly reports checking/unavailable state and disables credentials and
  submission until readiness is `ready`; it must never label an unavailable
  platform as invalid credentials.
- `openemsRpc` must reject stalled requests with a transport timeout distinct
  from JSON-RPC backend errors.
- Keyboard RPC requests are suppressed until readiness is `ready`, for both
  unauthenticated login and authenticated normal/dialer/hide actions.

### Tests Required

- Verify a timeout rejects a pending request and a JSON-RPC error remains a
  backend error.
- Verify login automatically enables without reload after a ready response and
  keyboard actions are not sent before readiness.
- Run `npm run check` and `npm run build`.

---

### 1. Scope / Trigger

This contract applies to changes in the authenticated app shell, header menu
button, desktop sidebar, or mobile navigation drawer.

### 2. Signatures

- `Header({ onMenuToggle, isMobile, navigationExpanded })`
- `Sidebar({ collapsed })`
- Browser preference key: `maxiems.sidebar.collapsed`

### 3. Contracts

- Desktop and mobile navigation use independent state. At widths above 768px,
  the menu button switches between the normal sidebar and a 72px icon rail. At
  widths of 768px or less, it opens or closes an overlay drawer and never changes
  the persisted desktop preference.
- Desktop collapse is restored from local storage after mount and saved only
  when the desktop toggle changes it. Storage failures retain usable in-memory
  behavior.
- The collapsed rail hides labels, keeps every route available as an icon, and
  supplies each link with an accessible label and title. The menu button exposes
  `aria-controls="app-sidebar"`, the current `aria-expanded` state, and a
  mode-specific action label.
- Collapsed branding uses `AT-Energy-Key-visual.png` with proportional
  containment; expanded and mobile navigation retain the full logo treatment.
- Main content uses flexible width with `min-width: 0` so it expands and shrinks
  with the sidebar without horizontal overflow.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| Desktop menu toggle | Toggle 72px rail and persist the new preference |
| Mobile menu toggle | Toggle overlay drawer only; preserve desktop preference |
| Resize desktop to mobile | Close the mobile drawer and ignore desktop collapse for drawer width |
| Local storage unavailable | Default expanded and continue toggling in memory |
| Collapsed navigation | Keep links keyboard-accessible with labels/tooltips |

### 5. Good/Base/Bad Cases

- Good: collapse the desktop sidebar, reload, and receive the same icon rail;
  resize to mobile and open a full-width drawer without losing that preference.
- Base: no stored preference produces the normal expanded desktop sidebar.
- Bad: use one `sidenavOpen` boolean for both breakpoints; resizing can hide the
  desktop navigation or overwrite a desktop preference while using mobile.

### 6. Tests Required

- Run `npm run check` and `npm run build`.
- Verify desktop expand/collapse, reload persistence, icon links, accessible menu
  state, and proportional key-visual rendering.
- Verify mobile open/close, overlay dismissal, resize transitions, and that mobile
  actions do not modify `maxiems.sidebar.collapsed`.

### 7. Wrong vs Correct

#### Wrong

```ts
let sidenavOpen = $state(true); // Shared by desktop collapse and mobile drawer.
```

#### Correct

```ts
let mobileSidenavOpen = $state(false);
let desktopSidenavCollapsed = $state(false);
```

Breakpoint-specific state keeps the two navigation behaviors independent.

---

## Forbidden Patterns

<!-- Patterns that should never be used and why -->

Do not use one state variable for both the mobile drawer and desktop sidebar
collapse. Do not remove labels without equivalent accessible names.

---

## Required Patterns

<!-- Patterns that must always be used -->

Keep desktop collapse persistence client-only and tolerate unavailable browser
storage. Keep route links mounted in collapsed mode.

---

## Testing Requirements

<!-- What level of testing is expected -->

For app-shell changes, run Svelte checks and production build, then manually
exercise both sides of the 768px breakpoint.

---

## Code Review Checklist

<!-- What reviewers should check -->

Check independent breakpoint state, keyboard/accessibility labels, persisted
desktop preference, image aspect ratio, and content overflow.
