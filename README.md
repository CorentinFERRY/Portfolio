# Portfolio

A personal portfolio that displays the GitHub projects I am proud of. The
backend calls the GitHub API from the server side only, I choose which
repositories to publish through an admin dashboard, and the public site shows
the selected projects as cards.

This repository is also a showcase of my skills, so code quality, tests,
security and Git hygiene matter as much as features.

## Stack

- Backend: Java 21, Spring Boot, Spring Security, Spring Data JPA, Maven
- Frontend: Vue 3 (Composition API, `<script setup>`), Vite, Pinia, Vue Router,
  Axios, TypeScript
- Tests: JUnit 5, Mockito, WireMock, Vitest, Vue Test Utils

The full stack is listed in AGENTS.md section 3.

## Structure

```
backend/    Spring Boot API
frontend/   Vue 3 application
docs/       Documentation and decisions
.githooks/  Git hooks (commit message check)
.github/    GitHub Actions workflow
AGENTS.md   Conventions and rules for AI coding agents working in this repository
```

`AGENTS.md` holds the conventions and rules that any AI coding agent working in
this repository must follow.

`backend/` is the Spring Boot API and `frontend/` the Vue 3 TypeScript
application: `views/` holds the pages of the router, `components/` their
parts, `services/` the only modules that call the API, and `__tests__/` the
specs with their shared helpers. Technical decisions are recorded as short
notes in `docs/decisions/`.

## Prerequisites

- Java 21. Maven is not needed: the Maven wrapper is committed, so `./mvnw` in
  `backend/` downloads and runs the required Maven version.

## Frontend

Prerequisite: Node 26. From `frontend/`, run `nvm use` (`.nvmrc` is provided).

```sh
cd frontend
npm ci
npm test
npm run type-check
npm run dev
npm run build
npm run preview
```

Use `npm install` only to add an approved dependency; otherwise use `npm ci`.

Pages: `/` shows the published projects, `/admin/login` the login form, and
`/admin` the admin dashboard, open only after `GET /api/auth/me` answers 200.
Its Projets tab lists every repository GitHub returns, each with a checkbox:
a change is sent as the `PUT` or `DELETE` of its selection, and the box moves
only once the backend has confirmed it. Decisions are in
`docs/decisions/0015-frontend-router.md`, `0016-admin-repository-service.md`
and `0017-admin-projects-tab.md`.

`npm test` fails any test during which Vue warns, even a passing one
(`docs/decisions/0018-vue-warning-guard.md`). Vitest prints the console of the
failed tests only; to see the console of every test, run
`npm test -- --disableConsoleIntercept`.

To see real projects in dev, start the backend first, then `npm run dev`: Vite
proxies `/api` requests to `PORTFOLIO_BACKEND_URL`, which defaults to
`http://127.0.0.1:8080` (see `.env.example`).

`npm run dev` and `npm run preview` serve the document with a strict
Content-Security-Policy, `Referrer-Policy: no-referrer`,
`X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY`, defined in
`frontend/security-headers.ts`. Responses relayed from `/api` keep the API's
own headers.

Vite 8.4 allows only one dev server per project (`vite:command-lock`): a second
`npm run dev` for the same project stops at startup, even on another port.
Stop the running dev server first. `npm run preview` is not blocked by a dev
server.

## Commands

The commands are kept in AGENTS.md section 4; always use the exact commands
recorded there.

Build the backend first with the full build command, then start the packaged jar
from `backend/` so the relative H2 URL resolves inside this module:

```sh
cd backend && java -jar target/portfolio-backend-0.0.1-SNAPSHOT.jar
```

Export the GitHub variables described below before starting the jar. Never pass
the token as a command-line argument: it would be visible in `ps` and in the
shell history.

## Getting started

```sh
git clone <url>
cd portfolio

# Required once per clone: the hook is not activated by cloning.
git config core.hooksPath .githooks

cp .env.example .env
```

Then fill in `.env` with real values. `.env` is ignored by Git and must never be
committed; `.env.example` holds fake values only.

## Local persistence

The backend stores the published repository selection and the content of the
home page in a local H2 file. The URL `jdbc:h2:file:./data/portfolio` is
relative to the launch directory: started from `backend/`, the file is
`backend/data/portfolio.mv.db`; started from the repository root, it would be
`./data/portfolio.mv.db`. H2 files (`*.mv.db`) are ignored by Git.

Tests use the in-memory H2 database from `application-test.yml`, and the H2
console is disabled. The schema and the persistence decisions are recorded in
`docs/decisions/0006-selection-persistence.md` and
`docs/decisions/0019-home-content-persistence.md`.

### Initial home content

The first start on a database without home content saves the one of
`backend/src/main/resources/home/initial-content.json`: profile, bubbles, steps
and main hobbies. The log gives the number of rows saved, never a value. An
invalid file stops the startup.

Later starts change nothing: the file is not read again, so editing it has no
effect on a database already filled. To start without this content, add
`--portfolio.home.seed.enabled=false` to the jar command.

To start again from an empty database, stop the backend, then delete
`backend/data/portfolio.mv.db`. **This also erases the selection of published
repositories, and the changes made by the admin to the home content.**

A database created before slice 11d has no `full_name` column in
`home_profile`, and `schema.sql` never changes a table that already exists. The
backend should then refuse to start, since Hibernate validates the columns
(deduced from the configuration, not run). Stop the backend, then move
`backend/data/portfolio.mv.db` out of `backend/data/` instead of deleting it:
the file still holds the selection of published repositories and the old
content. The next start creates a new database.

In the initial content file, the e-mail `contact@example.com` is the only provisional value:
it must be replaced from the dashboard before the site goes live. `workRhythm`
is absent on purpose: it is optional, and stays empty until it is filled from
the dashboard. The dashboard cannot edit the home content yet (slice 11e).

### Home content route

- `GET /api/home`: public, the content of the home page for the public
  site; answers 200 with the profile, the five bubble groups in display
  order (a group without a bubble has `labels: []`), the steps and the main
  hobbies. No id and no position; an absent value is `null`; codes are
  written by their name. Abridged example:

  ```json
  {
    "profile": {
      "fullName": "Someone Example",
      "status": "SEEKING_JOB",
      "availability": "AVAILABLE_LATER",
      "availabilityNote": null,
      "location": "Nantes",
      "title": "Backend developer",
      "presentation": "First line\nSecond line",
      "email": "someone@example.com",
      "linkedin": null,
      "githubUrl": "https://github.com/someone",
      "cvLink": "/cv.pdf",
      "workRhythm": null
    },
    "bubbleGroups": [
      {"group": "QUALITY", "labels": ["Rigorous"]},
      {"group": "OTHER_HOBBY", "labels": []},
      {"group": "LANGUAGE", "labels": ["Java", "TypeScript"]},
      {"group": "FRAMEWORK", "labels": ["Spring Boot", "Vue"]},
      {"group": "TOOL", "labels": ["Git", "Maven"]}
    ],
    "steps": [
      {"type": "EXPERIENCE", "title": "Apprentice developer", "place": "Lyon",
       "detail": "Backend team", "startYear": 2024, "startMonth": 9,
       "endYear": null, "endMonth": null}
    ],
    "mainHobbies": [
      {"title": "Reading", "description": "Mostly novels"}
    ]
  }
  ```

- Without a profile, it answers 503 `{"error":"profile_unavailable"}`: for
  a short time during the first start, before the initial content is saved,
  and for good when the backend runs with
  `--portfolio.home.seed.enabled=false` on an empty database.

Any other method on this path answers 403. The texts are returned as they
are stored, never escaped: the page must render them escaped. Decisions and
limits are in `docs/decisions/0020-public-home-read.md`. The admin routes that
change this content are in "Admin home routes" below.

## Git workflow

Gitflow, described in full in AGENTS.md section 6:

- `main`: production, receives merges from `release/*` and `hotfix/*` only
- `develop`: integration branch, all feature work ends here
- `feature/<slice-number>-<short-description>`: one slice, one branch, from
  `develop`
- `release/<x.y.z>` and `hotfix/<short-description>` for stabilisation and fixes

Feature branches reach `develop` through a pull request that is squash merged,
with the pull request title written as a Conventional Commit. I review and
merge; the agent never commits or pushes without my approval.

## Commit rules

Every message follows Conventional Commits 1.0, as specified in AGENTS.md
section 7:

```
<type>[(scope)][!]: <description>

[optional body]

[optional footer]
```

The scope is optional but must be a lowercase token when present. The whole
subject line is limited to 72 characters. Add `!` after the type or the scope
for a breaking change. A rejected message must be fixed, never bypassed:
`--no-verify` is forbidden.

## Git hooks

`.githooks/commit-msg` rejects any subject that does not follow the rules above.
It needs only a POSIX shell and the standard utilities `sed`, `tr`, `grep` and
`wc`, which are available wherever Git is normally installed. The same script
checks a message file outside Git, which is how CI reuses it.

Enable it once per clone:

```sh
git config core.hooksPath .githooks
```

`core.hooksPath` is local configuration, so a fresh clone has no hook until you
run that command. Check it at any time with:

```sh
git config --get core.hooksPath
git rev-parse --git-path hooks/commit-msg
```

The hook is not the only gate. A clone can have it disabled or bypassed, so the
CI check in AGENTS.md section 7 is the enforcing gate and the hook gives
early feedback. The reasoning is recorded in
`docs/decisions/0001-conventional-commit-hook.md`.

Two things the hook does not cover, both documented in AGENTS.md section 6:

- `git revert -e` does not run the hook, so a revert message written in the
  editor is only checked by CI. Revert with `git revert --no-commit` followed by
  `git commit` when you want the local check.
- A plain `git pull` may refuse on diverged branches or merge and produce a
  message the hook rejects. Use `git pull --rebase`.

## Continuous integration

`.github/workflows/ci.yml` runs on pushes and pull requests to `develop` and
`main`, with three jobs:

- `check-commits` runs both script test suites, then checks every commit
  message of the event range with `.github/scripts/check-commits.sh`, which
  reuses the hook above. On a pull request it also checks the title as GitHub
  will write it after the squash merge.
- `backend-build` runs `./mvnw clean verify` in `backend/` with Java 21.
- `frontend-build` runs `npm ci`, `npm test`, `npm run type-check` and
  `npm run build` in `frontend/` with the Node version of `frontend/.nvmrc`.

Both script test suites run locally with:

```sh
sh .githooks/commit-msg.test.sh
sh .github/scripts/check-commits.test.sh
```

The workflow uses no repository secret, only the automatic read-only token
used by the checkout, Java setup and Node setup actions; the values of the event
reach the script through environment variables only. The reasoning is recorded in
`docs/decisions/0003-ci-workflow.md`.

## Security

- The GitHub token is read from an environment variable on the backend only. It
  must never appear in the frontend, in logs, in API responses, in tests or in
  Git history. Use a fine-grained, read-only token with the minimum scope.
- `.env` holds real values and is ignored. `.env.example` is the only env file
  that is committed.
- The browser never calls the GitHub API. Secrets and key files, local
  databases and `application-local.*` are ignored by `.gitignore`.
- Every API response carries a Content-Security-Policy,
  `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff` and
  `X-Frame-Options: DENY`, errors included. Vite sends the same kind of headers
  for the document in dev and preview (see the Frontend section).
- CORS is closed by default: only the origins listed in
  `PORTFOLIO_CORS_ALLOWED_ORIGINS` may read API responses cross-origin, with
  `GET` only.

The full security rules are in AGENTS.md section 9.

## Environment variables

The backend reads the GitHub API credentials from environment variables (loaded server-side only). Spring Boot does not automatically load a `.env` file. To load them in a shell, use:

```sh
# In a separate terminal
set -a
. .env  # or your environment file
set +a

cd backend
./mvnw spring-boot:run
```

The same exported variables apply to the packaged jar command in the Commands
section. `.env.example` is the only committed template and contains fake values;
the token must come from the environment, never from a command-line argument.

Required variables (documented with fake values in `.env.example` only):
- `GITHUB_TOKEN`: fine-grained, read-only token for the GitHub API (never committed)
- `GITHUB_OWNER`: GitHub account/owner to list public repositories for
- `GITHUB_API_BASE_URL`: optional, blank or unset falls back to https://api.github.com
- `GITHUB_CONNECT_TIMEOUT_MS`: optional, defaults to 3000 ms; must be strictly positive
- `GITHUB_READ_TIMEOUT_MS`: optional, defaults to 10000 ms; must be strictly positive
- `GITHUB_CACHE_TTL_MS`: optional, defaults to 300000 ms; must be strictly positive
- `GITHUB_CACHE_MAXIMUM_SIZE`: optional, defaults to 100; must be strictly positive
- `GITHUB_LOAD_TIMEOUT_MS`: optional, longest wait of a request for a GitHub
  load, defaults to 15000 ms; from 1 to 60000. Beyond it the API answers 503
  `{"error":"github_unavailable"}` and the load keeps running for later callers
- `GITHUB_LOAD_POOL_SIZE`: optional, threads of the dedicated pool that runs
  GitHub loads, defaults to 2; from 1 to 16
- `GITHUB_LOAD_QUEUE_CAPACITY`: optional, loads waiting for a thread of that
  pool, defaults to 10; from 0 to 100

A non-positive HTTP timeout, cache TTL or maximum size, or a load setting out
of its range, stops startup instead of falling back to the default. A zero HTTP
timeout would mean an infinite wait.

Optional CORS variable:
- `PORTFOLIO_CORS_ALLOWED_ORIGINS`: comma-separated browser origins allowed to
  call the API cross-origin, for example
  `https://portfolio.example,http://localhost:5173`. Defaults to empty: every
  cross-origin request is rejected. Each origin is exact: `https`, or `http`
  only for `localhost` and `127.0.0.1` with an explicit port. Wildcards, paths,
  a trailing slash, a query or a fragment stop startup. The Vite dev proxy does
  not need it, because proxied requests are same-origin.

### Admin authentication

Do not deploy before HTTPS is in place (slice 13): the session cookie is
`Secure`, so a browser only sends it over HTTPS.

Variables, checked at startup; an invalid value stops startup with a message
that never shows the value:
- `PORTFOLIO_ADMIN_USERNAME`: required, 1 to 64 characters among `A-Z`,
  `a-z`, `0-9`, `.`, `_` and `-`
- `PORTFOLIO_ADMIN_PASSWORD_HASH`: required, BCrypt hash of the admin
  password (`$2a$`, `$2b$` or `$2y$`), cost from 12 to 14
- `PORTFOLIO_AUTH_JWT_SECRET`: required, Base64 key that signs the session
  token, at least 32 bytes once decoded. Anyone who knows it can forge an
  admin session
- `PORTFOLIO_AUTH_TOKEN_TTL_MINUTES`: optional, session lifetime, defaults to
  30 minutes; from 5 to 120
- `PORTFOLIO_AUTH_LOGIN_MAX_FAILURES`: optional, failed login attempts counted
  in one window before the next attempt is refused, defaults to 3 when unset
  or empty; from 3 to 100
- `PORTFOLIO_AUTH_LOGIN_WINDOW_MINUTES`: optional, length of that window in
  minutes, defaults to 15 when unset or empty; from 1 to 60

Generate the password hash with `htpasswd`, from the `apache2-utils` package
on Debian and Ubuntu, or `httpd-tools` on Fedora. It prompts for the password,
so the password never enters the shell history:

```sh
htpasswd -nBC 12 ''
```

It prints `:$2y$12$...`, for an empty username. Remove the leading `:`, and
write the value between single quotes in the environment file, because the
hash contains `$` signs and the file is loaded by the shell:

```sh
PORTFOLIO_ADMIN_PASSWORD_HASH='$2y$12$...'
```

Generate the JWT secret (32 random bytes, Base64):

```sh
openssl rand -base64 32
```

Routes, under `/api/auth`:
- `GET /api/auth/csrf`: public, answers 204 and sets the CSRF cookie
- `POST /api/auth/login`: public, CSRF protected, JSON
  `{"username","password"}`; 204 with the session cookie, 401
  `{"error":"invalid_credentials"}`, or 429 `{"error":"too_many_attempts"}`
  once login attempts are blocked
- `POST /api/auth/logout`: public, CSRF protected, answers 204 and clears the
  session cookie
- `GET /api/auth/me`: authenticated, answers 200 `{"username"}`, or 401
  `{"error":"unauthorized"}`

Routes, under `/api/admin`, where a repository is identified by its GitHub id:
- `GET /api/admin/repositories`: every repository GitHub returns, with
  `id`, `name`, `description`, `language`, `pushedAt` and `selected`, newest
  push first; 503 `{"error":"github_unavailable"}` or 502
  `{"error":"github_error"}` when GitHub fails
- `PUT /api/admin/repositories/{id}/selection`: adds the repository to the
  published selection; 204, also when it is already selected, 400
  `{"error":"invalid_request"}` for an invalid id, 404
  `{"error":"repository_not_found"}` when the id is not one of my
  repositories, or the same 503 and 502; nothing is written when it refuses
- `DELETE /api/admin/repositories/{id}/selection`: removes the repository
  from the selection; 204, also when it was not selected, or 400
  `{"error":"invalid_request"}`; GitHub is never called

A change of the selection shows on the next `GET /api/projects`. Without a
valid session cookie, an admin route answers 401 `{"error":"unauthorized"}`;
a `POST`, `PUT` or `DELETE` without the CSRF token answers 403, since the CSRF
check runs first.

`/api/admin/**` requires the session cookie, and its `POST`, `PUT` and
`DELETE` routes also require the CSRF token. On `/api/admin/**` and `/api/auth/**`, a
request from another origin is refused, even from an origin of the CORS allow
list. Two cookies, both `Secure`, `SameSite=Strict`, `Path=/` and without
`Domain`, as the `__Host-` prefix requires:
- `__Host-portfolio_auth`: the signed session token, `HttpOnly`, with a
  `Max-Age` equal to the session lifetime
- `__Host-XSRF-TOKEN`: the CSRF token, readable by the frontend, which sends
  it back in the `X-XSRF-TOKEN` header. The answer to an authenticated request
  clears it, even for a `GET`: call `GET /api/auth/csrf` just before each write

Login attempts are limited by a fixed window that starts at the first counted
failure. Once the limit is reached, every login attempt, even with the right
password, gets the 429 with a `Retry-After` header holding the window length in
seconds, until the window ends; a successful login resets the counter. The
counter is global, a deliberate trade-off: failed attempts from anyone count,
so a third party can delay the admin login until the end of the window. It is
kept in memory and restarts from zero when the backend restarts.

Decisions and limits are in `docs/decisions/0012-admin-authentication.md` and
`docs/decisions/0013-login-rate-limiting.md`.

On every route, an unreadable or invalid JSON body and an unsupported
`Content-Type` get 400 `{"error":"invalid_request"}`, never 415, and nothing
the client sent reaches the logs or the answer
(`docs/decisions/0014-invalid-request-handling.md`).

Never commit `.env` files. Tokens must never appear in frontend, logs, API responses, tests or Git history.

### Admin home routes

The admin reads and changes the content of the home page under
`/api/admin/home`, with the session cookie and the CSRF token described above.
The profile, the bubbles, the steps and the main hobbies can all be changed.

- `GET /api/admin/home`: 200 with the content of `GET /api/home`, plus the
  `id` of each bubble, step and main hobby. A group holds
  `"bubbles": [{"id": 1, "label": "Git"}]` instead of `labels`
- `PUT /api/admin/home/profile`: replaces the whole profile, with the 12 keys
  of the public one; 204. An optional value left out is cleared
- `POST /api/admin/home/bubbles`: `{"group":"TOOL","label":"Docker"}`; 201
  with `{"id","label"}`. The bubble goes to the end of its group
- `PUT /api/admin/home/bubbles/{id}`: `{"label":"Docker"}`; 204
- `DELETE /api/admin/home/bubbles/{id}`: 204
- `PUT /api/admin/home/bubbles/groups/{group}/order`: `{"ids":[3,1,2]}`, all the
  ids of the group in their new order; 204
- `POST /api/admin/home/steps`: 201 with the `id` and the stored values. The
  step goes to the end of the timeline. `type` is `EDUCATION` or `EXPERIENCE`;
  only `type`, `title` and `startYear` are required, and an ongoing step has no
  end:

  ```json
  {"type": "EXPERIENCE", "title": "Apprentice developer", "place": "Lyon",
   "detail": "Backend team", "startYear": 2024, "startMonth": 9,
   "endYear": null, "endMonth": null}
  ```

- `PUT /api/admin/home/steps/{id}`: replaces the whole step, with the same 8
  keys; 204. An optional value left out is cleared
- `DELETE /api/admin/home/steps/{id}`: 204
- `PUT /api/admin/home/order/steps`: `{"ids":[3,1,2]}`, all the ids of the
  timeline in their new order; 204
- `POST /api/admin/home/hobbies`:
  `{"title":"Reading","description":"Mostly novels"}`; 201 with
  `{"id","title","description"}`. The main hobby goes to the end of the list
- `PUT /api/admin/home/hobbies/{id}`: the same 2 keys; 204. Both texts are
  required: a text left out is refused, never cleared
- `DELETE /api/admin/home/hobbies/{id}`: 204
- `PUT /api/admin/home/order/hobbies`: `{"ids":[2,1]}`, all the ids of the main
  hobbies in their new order; 204

A group holds 20 bubbles at most, the timeline 20 steps, and the list of main
hobbies 10. The initial content file follows the same limits. The groups are
`QUALITY`, `OTHER_HOBBY`, `LANGUAGE`, `FRAMEWORK` and `TOOL`.

A refused write changes nothing, and answers a code, never the value that was
sent:

| Status | Body | Cause |
| --- | --- | --- |
| 400 | `{"error":"invalid_request"}` | unusable body, id, group or list of ids; an unknown field is refused |
| 400 | `{"error":"invalid_content","field":"profile.githubUrl","rule":"github_path"}` | a broken content rule, with its field and its code |
| 404 | `{"error":"bubble_not_found"}` | no bubble has this id |
| 404 | `{"error":"step_not_found"}` | no step has this id |
| 404 | `{"error":"hobby_not_found"}` | no main hobby has this id |
| 409 | `{"error":"duplicate_bubble"}` | the label is already in the group, whatever its case; steps and main hobbies have no such rule |
| 409 | `{"error":"limit_reached"}` | the group, the timeline or the list of main hobbies is full |
| 409 | `{"error":"stale_order"}` | the list is not exactly the stored elements: read them again |
| 500 | `{"error":"internal_error"}` | failure of the database |
| 503 | `{"error":"profile_unavailable"}` | no profile yet, for the `GET` too; a `PUT` never creates it |

Decisions and limits are in `docs/decisions/0021-admin-home-writes.md`.

## GitHub client cache

The backend caches the repository list for the configured owner in memory with
Caffeine. A second call within the TTL reuses the same immutable list, including
when the first result was empty. After the TTL, the next call reloads from
GitHub; if GitHub fails, the exception is raised and no stale value is served.
Failures are never cached; a later call retries. Concurrent callers
share the in-flight load: one HTTP request serves all of them, and they receive
the same exception type if it fails. The maximum cache size is a defensive bound;
with a single owner key it does not trigger eviction.

The official build command is `cd backend && ./mvnw clean verify` (AGENTS.md
section 4).

## GitHub client verification

Review date: 2026-11-17. The decision date of ADR 0004 remains 2026-10-09
(`docs/decisions/0004-github-client.md`, field `Date`). Test provenance is
tracked in `docs/slice2-requirements.md`.

- GitHub documentation pages: non vérifié. No external documentation page is
  claimed as verified for this client.
- WireMock 3.13.2 is a test-scope dependency (`backend/pom.xml`, dependency
  `wiremock-standalone`) used as the local HTTP server by the client tests
  (`GithubApiClientTest#listsPublicRepositoriesFiltersAndMapsFields`,
  `GithubApiClientPaginationTest#followsPagination`,
  `GithubApiClientOpenApiFixtureTest#deserializesOfficialExampleAndIgnoresUnknownFields`,
  `GithubApiClientSecondServerTest#nextLinkToSecondServerIsRejectedWithoutRequest`)
  instead of calling the real GitHub API (`AGENTS.md`, section 8; WireMock is
  listed in section 3).
- Fixture provenance: recorded in `docs/decisions/0004-github-client.md` and in
  the `GithubApiClientOpenApiFixtureTest` class header.
- OpenAPI source repository LICENSE: non vérifié. A 2026-11-17 GET to
  `https://raw.githubusercontent.com/github/rest-api-description/main/LICENSE`
  returned HTTP 404, 14 bytes; no license text was stored in this repository.
