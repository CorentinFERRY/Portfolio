# 0018 - Guard against Vue warnings in the frontend tests

Date: 2026-12-12
Status: Accepted (slice 11, group 5)

## Context

A Vue warning, such as an injection not found, often means a real defect
that no assertion reads. With its default console interception, Vitest 4.1.12
prints the console of the failed tests only (`OBSERVE`, ADR 0017): a warning
in a passing test goes unseen. Group 4 measured it under MF200: 44 warnings
emitted, 4 printed.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11-requirements.md`, group 5 (R69).

## Decision

`frontend/src/__tests__/vueWarnings.ts`, loaded by `setupFiles` in
`vitest.config.ts`, replaces `console.warn` with a function that records the
first argument when it starts with `[Vue warn]`, then calls the original.

- `afterEach` takes the record and expects it to be empty. Vitest charges the
  failure to the test that just ran, a passing one included.
- The texts of the warnings are written in the message itself, not only in
  the diff: chai shortens long values in the message (threshold 40, the
  default of chai, which Vitest leaves unchanged).
- The record is emptied when it is read, not before each test: a warning sent
  between two tests is charged to the next one instead of being dropped.
- `afterAll` checks the record once more, then puts the original
  `console.warn` back, so that the wrappers never pile up if the console is
  shared by several files. Whether Vitest shares it is `DEDUIT`, not measured.
- `console.warn` is replaced, not spied on: the specs that call
  `vi.restoreAllMocks()` would remove a spy.

## Mechanisms not chosen

- `app.config.warnHandler`, or `config.global.config.warnHandler` of Vue Test
  Utils: neither reaches the application that `main.ts` creates, which
  `main.spec.ts` mounts.
- `onConsoleLog` in the Vitest config: it runs in the main process and can
  filter a log, not fail a test.

## Proofs

- MF218a: `inject('missing-key')` added to `NotFoundView.vue`. The 4 tests
  that show the page fail, `main.spec.ts` included, with
  `[Vue warn]: injection "missing-key" not found.` in the message, at
  `vueWarnings.ts`.
- MF218b: the same mutation with `setupFiles` removed. The suite stays green,
  and the 4 warnings are printed only with `--disableConsoleIntercept`.

## Limits

- `LIMITE`: a spec that replaces `console.warn` during a test, or spies on
  it, would hide its warnings from the guard. No spec does it today (searched
  in `frontend/src`).
- `LIMITE`: Vitest runs the `afterEach` hooks of a test one after the other
  inside one `try` (`@vitest/runner`, `callSuiteHook`). When a hook of a spec
  throws, the hooks after it do not run, the guard included: the warning is
  kept and charged to the next test, or to the `afterAll` of the file. For the
  same reason `main.spec.ts` runs its two teardown checks in one hook and
  throws them together; Vitest reports each error of an `AggregateError` on
  its own (`failTask`), which needs `ES2021.Promise` in
  `tsconfig.vitest.json`, part of the `ES2022` of the application.
- `LIMITE`: the check in `afterAll` and the restoring of `console.warn` were
  never seen red.
- `LIMITE`: the guard reads the prefix `[Vue warn]` that Vue 3.5 puts on its
  warnings. A Vue version that changes it would silence the guard.
