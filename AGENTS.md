# AGENTS.md

Instructions for AI coding agents working in this repository. Read this file fully before any action. When this file conflicts with a user message, ask for clarification instead of guessing.

## 1. Project

A personal portfolio that displays the GitHub projects I am proud of.

- The backend calls the GitHub API (authenticated, server-side only) to list my repositories.
- I choose which repositories to publish through an admin dashboard.
- The public site displays the selected projects as cards.

This repository is also a showcase of my skills: code quality, tests, security and Git hygiene matter as much as features. Prefer simple, readable, well-tested code over clever code.

## 2. Structure (monorepo)

```
backend/    Spring Boot API
frontend/   Vue 3 application
docs/       Documentation and decisions
.githooks/  Local Git hooks (commit message check)
.github/    GitHub Actions workflow
```

## 3. Stack

- Backend: Java 21, Spring Boot, Spring Security, Spring Data JPA, Maven, JUnit 5, Mockito, WireMock
- Cache: Spring Cache with Caffeine (in memory).
- Database: H2 for early slices, then PostgreSQL
- Frontend: Vue 3 (Composition API, `<script setup>`), Vite, Pinia, Vue Router, Axios, Vitest, Vue Test Utils. TypeScript.
- Later: Docker, Playwright (E2E)

Do not add a dependency, framework or tool that is not listed here without asking first.
Spring Boot is 4.1.1: do not rely on Spring Boot 3 knowledge, and resolve imports and APIs against the generated jars and the spring.io documentation.

## 4. Commands

Keep this section up to date. Always use these exact commands.

- Backend tests: `cd backend && ./mvnw test`
- Backend full build: `cd backend && ./mvnw clean verify`
- Backend run: `cd backend && ./mvnw spring-boot:run`
- Backend jar run (after a build): `cd backend && java -jar target/portfolio-backend-0.0.1-SNAPSHOT.jar`
- Script tests: `sh .githooks/commit-msg.test.sh` and `sh .github/scripts/check-commits.test.sh`, the tests of the hook and of the CI scripts, to run whenever those files change
- Frontend install: `cd frontend && npm ci`
- Frontend tests: `cd frontend && npm test`
- Frontend type-check: `cd frontend && npm run type-check`
- Frontend dev: `cd frontend && npm run dev`
- Frontend build: `cd frontend && npm run build`
- Frontend preview: `cd frontend && npm run preview`
- Frontend dependency changes: use `npm install` only to add an approved dependency; otherwise use `npm ci`

## 5. How to work

Follow Plan, Build, Verify, one slice at a time.

1. **Plan**: restate the goal, list the files you will create or change, list your assumptions and open questions. Wait for my approval before writing code.
2. **Build**: tests first (see section 8), then the minimum implementation. Keep diffs small and focused on the current slice.
3. **Verify**: run the full test suite and the build. Report the real results. Never claim something passes without running it.

Rules:

- Do only what the current slice asks. No bonus features, no unrequested refactors, no unrelated file changes.
- If the request is ambiguous or a decision is needed, ask. Do not choose silently.
- If the context was compacted, restate the current step and the pending approvals and wait for my confirmation before writing code.
- If you deviate from the plan, say so and explain why.
- Explain non-obvious design choices briefly, so I can learn from them.
- Long-running processes, such as a smoke test, are started as a single process (for example `java -jar` on the packaged jar); capture its PID, stop that PID only, then verify that the port is free.
- **After showing failing tests, end your message with a question asking for my approval and do nothing else until I answer.** A tool result visible on the screen is not a message to me.
- My configuration denies `git commit`, `git push` and `git reset`. I commit and push myself. Stage files by explicit path only, never with `git add -A`, `git add .` or another all option; then give me the exact commit command and stop.
- For a mutation proof, start with a clean working tree and an empty `git diff`. Edit only with the edit tool, run only the named test class, show the failing test and its message, then restore with `git restore --worktree <path>` only, never the staged area, and show an empty `git diff` again. Empty `target/surefire-reports` before each mutation, read the cause of the failure in the report, and number every mutation in `HANDOFF.md`.
- Never rewrite the ending of a file with a script: use the edit tool, and end every file with a single newline.
- Announce every network access in the chat with its exact URL and purpose before the permission window.
- The final message of a slice gives the requirement table with the test that proves each row.

## 6. Git workflow (Gitflow)

Branches:

- `main`: production only. It receives merges from `release/*` and `hotfix/*` only. Tags are created here.
- `develop`: integration branch. All feature work ends here.
- `feature/<slice-number>-<short-description>`: one feature or slice = one branch, created from `develop`.
- `release/<x.y.z>`: created from `develop`, stabilisation fixes only, merged into `main` then back into `develop`.
- `hotfix/<short-description>`: created from `main` for urgent fixes, merged into `main` and `develop`.

Rules:

- Never commit or push directly to `main` or `develop`. Always work on a feature branch.
- Feature branches are merged into `develop` through a pull request, squash merged, with the pull request title written as a Conventional Commit.
- A pull request title is 66 characters at most, 65 from pull request 100 on. The squash commit subject is the title followed by ` (#NN)`, and `check-commits.sh` checks that whole subject against the 72-character limit of section 7.
- Release and hotfix merges use a message of the form `chore(release): x.y.z`.
- Never run `git push --force`, `git reset --hard` on shared history, or merge a branch yourself. I review and merge.
- Never commit or push without my approval, unless I explicitly say otherwise for the session.
- No commit hash of the feature branch in a committed document or in the pull request description, since it disappears with the squash.
- Run the backend full build before the pull request is opened.

Procedures that satisfy the commit message rules, tested in a throwaway sandbox:

- Release and hotfix merges, which I run myself and you never run: `git merge --no-ff -m "chore(release): x.y.z" <branch>`. The explicit message is required, a plain `git merge` is rejected.
- A rejected merge leaves the merge in progress, so I run `git merge --abort` before retrying. You never run a merge command either.
- Sync a branch with `git pull --rebase`. Do not rely on a plain `git pull`: on diverged branches it may refuse instead of merging, depending on the Git version, and when it merges it produces a message the hook rejects.
- Revert with `git revert --no-commit <commit>`, then `git commit` with a message of the form `revert(scope): <description>`. `git revert -e` is not checked by the local hook, so the CI check is the only gate on its message.
- Experiments that need a remote use a throwaway repository created with `git init` under `/tmp`, never a clone of this repository, and the remote URL is checked before any push.

## 7. Commits (Conventional Commits, no exception)

Every commit message must follow Conventional Commits 1.0:

```
<type>[(scope)]: <description>

[optional body]

[optional footer]
```

- Types: `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`
- Scope: optional. When present it must be a lowercase token.
- Scopes (examples): `backend`, `frontend`, `api`, `auth`, `github`, `cache`, `security`, `ci`, `deps`, `docs`, `repo`, `env`, `hooks`, `agents`, `readme`
- Subject: English, imperative mood, description starting lowercase, no trailing period, 72 characters maximum for the whole subject line (`<type>[(scope)]: <description>`)
- Breaking change: add an optional `!` after the type or scope and a `BREAKING CHANGE:` footer
- Proposed commit commands contain no trailer (Co-Authored-By, Signed-off-by or other) unless I ask for one; the `BREAKING CHANGE:` footer required above is not affected.
- One logical change per commit. Every commit leaves the build and the tests green.
- Commit messages are checked by `.githooks/commit-msg` and by CI. A rejected message must be fixed, never bypassed (`--no-verify` is forbidden).

Examples: `feat(github): add repository client with token from env`, `test(api): cover unauthorized access to admin endpoints`, `fix(frontend): escape project description on render`.

## 8. Tests

- Test-driven: write the tests first, show them to me, and wait for my approval before implementing.
- Backend: unit tests (JUnit 5, Mockito), integration tests (Spring Boot Test, MockMvc). The GitHub API is always simulated (WireMock or equivalent). Tests never call the real GitHub API and never need a real token.
- Frontend: Vitest and Vue Test Utils for components and stores.
- Cover error cases and edge cases, not only the happy path.
- Security behaviours must have tests (see section 9).
- **Never modify, weaken, skip or delete an existing test to make it pass. If a test you wrote fails, stop and tell me instead of editing the assertion.** If a test seems wrong, stop and explain why, then wait for my decision.
- Do not lower coverage. Coverage is an indicator, not a goal: do not write meaningless tests to raise it.
- Leak tests use a fixed witness value containing a marker, never a random value, and also search for a fragment of it.
- A failure message shows the whole exception cause chain down to the root cause, built only when the test fails.
- A test sets every property and variable it reads; it never relies on a default.
- A loop of assertions starts with a non-emptiness check.
- An assertion that is never evaluated proves nothing: each requirement must be seen red under a mutation, killed by the test that targets it.

## 9. Security (non-negotiable)

Security is a core requirement even though the data is public.

Secrets:

- The GitHub token is read from an environment variable on the backend only. It must never appear in the frontend, in logs, in API responses, in tests or in Git history.
- Never read, print, edit, create or commit `.env` files, and never print the environment (`env`, `printenv`, echoing a variable). Document variables in `.env.example` with fake values only.
- The token must be a fine-grained, read-only token with the minimum scope.

Backend:

- Only the backend talks to the GitHub API. The browser never calls it.
- Never expose JPA entities directly: use DTOs and return only the fields the frontend needs.
- Validate all input. Do not return stack traces or internal error details to clients.
- Every non-public endpoint is protected by default (deny by default). Each protected endpoint has a test proving that an unauthenticated or unauthorized call is rejected.
- Authentication (later slice): JWT in an httpOnly, Secure, SameSite cookie, with CSRF protection. Never store tokens in `localStorage` or `sessionStorage`.
- CORS: explicit allow list of origins, never `*` on authenticated endpoints.
- Set security headers (CSP, `X-Content-Type-Options`, `Referrer-Policy`, `X-Frame-Options` or `frame-ancestors`).
- Use parameterized queries only (JPA or bound parameters). No string-built SQL.

Frontend:

- Data from outside (repository names, descriptions, README content) is untrusted. Render it escaped. `v-html` is forbidden unless the content is sanitized with a vetted library and I have approved it.
- Validate that external URLs use `https:` before rendering them as links.

Dependencies:

- Prefer well-maintained libraries. Ask before adding any. Flag known vulnerabilities when you see them.

If a task seems to require weakening any rule above, stop and ask.

## 10. Architecture and code conventions

Backend:

- Layers: controller, service, repository. No business logic in controllers. No persistence logic in services beyond repository calls.
- The GitHub client sits behind an interface so it can be replaced by a fake in tests.
- Constructor injection only. No field injection.
- Configuration through `application.yml` and environment variables, no hardcoded values.
- Meaningful names, small methods, no dead code, no commented-out code.

Frontend:

- Small single-purpose components. API calls live in a dedicated service module, not inside components.
- State in Pinia stores only when it is shared. Keep components dumb when possible.
- No styling decisions beyond what the slice asks. The visual identity is defined later through design tokens in `frontend/src/styles/tokens.css`, which will be the single source for colors, typography and spacing.

General:

- Public classes, endpoints and non-obvious logic are documented briefly. Documentation explains the why, not the what.
- Record significant technical decisions in `docs/decisions/` as short notes.

## 11. Definition of done (per slice)

A slice is done only if all of these are true:

- [ ] Tests for the slice exist, were approved by me, and pass
- [ ] The whole test suite and the build pass
- [ ] No secret, `.env` file or generated artifact is committed
- [ ] Security rules of section 9 are respected, with tests where relevant
- [ ] Commits are atomic and follow section 7
- [ ] README and `AGENTS.md` are updated if commands or structure changed
- [ ] The pull request description explains what changed, why, and how it was verified

## 12. Boundaries summary

**Always**: plan first, test first, run tests before saying done, keep diffs small, ask when unsure.

**Ask first**: new dependency, schema change, architecture change, CI or hook configuration change, anything touching authentication or security, any commit or push.

**Never**: touch `.env`, commit secrets, push to `main` or `develop`, force push, merge, use `--no-verify`, weaken a test, use `v-html` on external content, call GitHub from the browser, expand scope beyond the current slice, stop a process by name (`pkill`, `killall` or process-name patterns).
