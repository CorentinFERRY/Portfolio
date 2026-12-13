# 0017 - Projects tab of the admin page

Date: 2026-12-12
Status: Accepted (slice 11, group 4)

## Context

`/admin` now lists the repositories of the admin, each with a checkbox that
publishes it or not. The page uses the service of ADR 0016, which only gives
typed errors with a fixed technical message. The tab has no style: the visual
identity comes in slice 12.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11-requirements.md`, group 4.

## Decisions

### Two components, one owner of the state

`AdminRepositoryList.vue` loads the list, sends the changes and keeps the
state of each row by id: the change pending, the message shown.
`AdminRepositoryRow.vue` receives `repository`, `pending` and `message`, and
emits `toggle`. The list emits `sessionExpired`; `AdminView.vue` answers by
opening the login page. The row holds no state, so a row created again cannot
lose a pending change.

### A fixed reaction per error

| Error | Reaction |
| --- | --- |
| `SessionExpiredError`, list or change | `/admin/login` by `replace`, without a message |
| `RequestForbiddenError` | "Modification refusée, réessayez" |
| `RepositoryNotFoundError` | "Dépôt introuvable sur GitHub, rechargez la liste" |
| `AdminUnavailableError`, change | "Modification non enregistrée, réessayez" |
| `UnknownOutcomeError`, or an error of no known type | "Résultat inconnu : la case n'est peut-être pas à jour, réessayez ou rechargez la liste" |
| Any failure of the list but a 401 | "Impossible de charger les dépôts pour le moment." |

The texts are constants of the page: no error text, and so no server text,
can reach the screen. An error of no known type is an unknown outcome, never a
refusal, as in ADR 0016.

The plan said "rechargez" for a 403. "Réessayez" was approved instead: the
service fetches a new CSRF token before each change, so a new attempt is
enough.

### No automatic reload

After an unknown outcome, the page does not read the list again by itself. A
"Recharger la liste" button is always shown, and a failed reload replaces the
list by the error, never by the old list, which could be wrong.

### The row alone is busy during a change

While a change is pending, its row says "Enregistrement…" and its box is
`aria-disabled`, never `disabled`, so that it keeps the keyboard focus. The
click is cancelled by `.prevent`, so the browser does not move the box before
the backend has answered, and a second click is ignored. The other rows stay
free.

### A local change after a success

After the 204, the box changes in the page, without reading the list again:
the backend has no other success, so the new state is known.

### A navigation, not ARIA tabs

`/admin` has a `nav` named "Administration" with a link "Projets", and a
section titled "Projets" that holds the list. "Se déconnecter" acts on the
whole administration, so it is in neither. ARIA tabs would require the keys
of a tab list for a single tab.

### Stubs in the tests of group 2

`AdminView.spec.ts`, `LoginView.spec.ts` and `logout.spec.ts` replace the
list by a stub, as they already did for `ProjectList`. Their fake backends
answer 204 to any other request, so a real list would add a request and an
error to what they check. No assertion changed.

### Additions approved during the group

- "Recharger la liste" is `aria-disabled` while a load or a change is
  pending, and its click is then ignored. A reload would replace every row,
  and the answer of a pending change would be lost.
- A change is ignored while a load is pending (C10): until the next render,
  the old row can still be clicked.
- `aria-describedby` links a box to its error message (C14).

## Limits

- `LIMITE`: after a 401 of the list, the list keeps showing "Chargement des
  dépôts…". Only the change of page to `/admin/login` replaces it.
- `LIMITE`: a 403 says "réessayez", but a new attempt only helps when the
  CSRF token was refused. As noted in ADR 0016, a 403 has no code of its own,
  so a CSRF refusal and a CORS one cannot be told apart.
- `LIMITE`: a 401 during a change sends the admin to the login page without
  saying why. A "session expired" message is a debt of slice 12.
- `LIMITE`: after an unknown outcome, a reload can come before the backend
  has finished the write (`DEDUIT`). ADR 0016 says that only the list can
  tell; it tells the state at the time it is read, not always the final one.
- `LIMITE`: the list goes through the GitHub cache, 5 minutes by default
  (`GITHUB_CACHE_TTL_MS`, ADR 0005), and "Recharger la liste" does not skip
  it (`DEDUIT`, `AdminRepositoryService`, `GithubPropertiesConfig`). A
  repository created or changed on GitHub can take that long to appear; the
  selection itself comes from the database.
- `LIMITE`: a selected repository that GitHub no longer returns is not
  listed, so it cannot be unchecked from the tab. It is not shown on the
  public site either, and comes back checked if GitHub returns it again
  (`DEDUIT`).
- `LIMITE`: a row can stay "Enregistrement…" up to 30 s, and the loading text
  up to 20 s: the limits of ADR 0016.
- `LIMITE`: jsdom does not turn a key into a click and does not remove the
  focus from a disabled element. The space key on a box, the focus during a
  change and the whole tab were checked by hand in group 5, in Chrome with
  NVDA (`docs/slice11-requirements.md`, "Manual verification"): all met,
  except the announcements below.
- `LIMITE` (`OBSERVE`): in Chrome with NVDA, no live region inserted
  already holding its text was announced: neither "Enregistrement…" nor
  "Chargement des dépôts…" (`role="status"`), nor the error of a row or of
  the list (`role="alert"`). Only the message of a row is read, as the
  description linked by `aria-describedby`, when its box gets the focus back.
  Every live region of the application is inserted that way: in this tab
  `AdminRepositoryList.vue:105` to `:107` and `AdminRepositoryRow.vue:21`
  and `:22`; elsewhere `AdminView.vue:48` and `:50`, `LoginView.vue:46`,
  `LoginForm.vue:71`, `LogoutButton.vue:32` and `ProjectList.vue:29` to
  `:31`. MDN gives this form as generally not announced, since a live region
  is announced when its content changes; the alert event that MDN also
  mentions was not enough here. Planned for slice 12, public site included:
  every region always rendered, empty at rest, whose text alone changes, and
  the checks that read these elements to be decided then, without weakening
  them.
- `LIMITE`: Vue ignores the events of an unmounted component, so no mutation
  of the emitting code shows a late 401 moving the visitor. Only a mutation
  that calls the router instead of emitting (MF200) does.
- `LIMITE`: with its default console interception, Vitest 4.1.12 does not
  print the console of passing tests, even with `--silent=false` (`OBSERVE`;
  the mechanism is not established). Run with `--disableConsoleIntercept`,
  the passing suite prints no Vue warning. Closed in group 5: the suite fails
  on any Vue warning, see `0018-vue-warning-guard.md`.

## Proofs

- Mutations MF123 to MF217, run on the whole suite, each killed as announced
  except MF144: its announcement was written for the unconditional form,
  played as MF216 and killed as announced.
- Layers that overlap were mutated alone, then together: the page and the
  service, for the text of a 403 (MF208) and of a failed list (MF209).
- Each of the 95 assertions added by the group was seen red at its own line
  under at least one mutation.
