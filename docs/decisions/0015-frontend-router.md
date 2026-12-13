# 0015 - Frontend router and admin guard

Date: 2026-12-10
Status: Accepted (slice 11, group 2)

## Context

The frontend had a single page, and the login form of slice 9 was not mounted
anywhere. The admin dashboard needs its own pages: a public page, a login page
and an admin page shown only to the signed-in admin.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11-requirements.md`, group 2.

## Decisions

### vue-router 4.6.5, pinned

- The version is exact in `package.json`, without a range.
- The `latest` tag of npm is on the 5.x line (5.6.1). The 4.x line is kept
  because 4.6.5 has a single direct dependency, `@vue/devtools-api`, while
  5.6.1 has 16 (`OBSERVE`, npm registry). Migrating to 5.x is to be evaluated
  again later.
- Both lines are supported according to `packages/router/SECURITY.md` in the
  `vuejs/router` repository, checked by the owner on 2026-12-10.
- The installation added two packages to the lockfile, `vue-router` 4.6.5 and
  `@vue/devtools-api` 6.6.4.
- `npm audit` gave the same result before and after: the 5 moderate
  vulnerabilities of the test tooling accepted in ADR 0008 (`glob`,
  `minimatch`, `editorconfig`, `js-beautify`, `@vue/test-utils`). They come
  from 4 advisories:
  - `glob`: GHSA-qxr8-q827-836c and GHSA-c6wh-w8c3-cv3g;
  - `minimatch`: GHSA-g3hv-75wg-m249 and GHSA-c859-jr93-m5j4.

### Routes

| Path | Page |
| --- | --- |
| `/` | Public project list |
| `/admin` | Admin page, after the session check |
| `/admin/login` | Login form, or `/admin` when already signed in |
| anything else | Not found page, rendered in place: the wrong URL stays visible |

URLs have no hash (`createWebHistory`).

### The session is checked in the view, not in a `beforeEnter` guard

`AdminView.vue` calls `GET /api/auth/me` each time it is mounted and keeps no
result between two entries. A 200 opens the page, a 401 leads to the login
page, and any other failure shows an error with a retry button.

A navigation guard can only accept, cancel or redirect. An unreachable backend
is none of these: the admin may well be signed in. With a guard, that state
would need a route or a global state of its own, and the page would stay blank
while the backend is silent, up to 10 s. In the view, the URL stays `/admin`
and the retry button simply checks again.

This check only decides what is displayed. The data is protected by the
backend, which denies by default (ADR 0012).

`LoginView.vue` makes the same call and shows the form only after the answer,
so that a late redirect never interrupts someone who is typing. When the
session is unknown, the form is shown: a login then gives its own error.

Both views ignore an answer that arrives after the visitor has left the page.

### No `redirect` parameter

The login always leads to the fixed path `/admin`. No target is read from the
URL, so there is no open redirect to filter, and the admin page adds no
parameter when it leads to the login page.

### `replace` for every redirect

The redirects after a 401, a login, a logout, or a visit to the login page
when already signed in all use `router.replace`. With `push`, the back button
would return to a page that redirects again.

### Logout

A successful logout leads to `/admin/login`. A failed one stays on `/admin`
with a fixed message, and the button can be used again.

## Limits

- `LIMITE`: after a logout that timed out, the backend may have closed the
  session although the page shows an error (`DEDUIT`). Trying again is safe:
  the logout is idempotent (ADR 0012).
- `LIMITE`: leaving the page while a login is pending is not tested. Vue
  ignores the event of an unmounted component (`DEDUIT`), so the visitor
  should not be moved.
- `LIMITE`: `/admin/login` has no `h1`. To be handled in slice 12, with the
  visual identity.
- `LIMITE`: the direct load of `/admin` in a real browser was checked by hand
  in group 5 of slice 11, with `npm run dev`, signed in and signed out. In
  production, the server must return
  `index.html` for the paths of the router; this fallback is left to slice 13.
- `LIMITE`: `App.spec.ts` and `main.spec.ts` do not install the fake
  `XMLHttpRequest`. A request added at startup would be really sent by these
  tests instead of failing cleanly. Closed in group 5 of slice 11: both
  install it, and MF20 replayed on the whole suite sent no real request (R70).
