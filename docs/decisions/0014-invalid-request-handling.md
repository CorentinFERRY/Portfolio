# 0014 - Invalid request handling

Date: 2026-12-02
Status: Accepted (slice 10, group 1)

## Context

R19 of slice 9 requires that no password reaches the logs or the errors. For
a request body, that protection was local to `AuthController`: its own
`@ExceptionHandler` answered 400 `{"error":"invalid_request"}` for an
unreadable body or a wrong Content-Type. Any other endpoint reading a body
was unprotected, and slice 10 adds the first admin endpoints that do.

Without a handler, `DefaultHandlerExceptionResolver` resolves the exception
and writes `Resolved [<exception>]` at WARN, the production level
(`OBSERVE`, mutation ME24 of slice 9, and the first red run of this group).
The exception message quotes what the client sent:

- the body token rejected by Jackson:
  `HttpMessageNotReadableException: JSON parse error: Unrecognized token '…'`;
- the rejected value of a validation:
  `MethodArgumentNotValidException: … rejected value […]`;
- the Content-Type: `HttpMediaTypeNotSupportedException: Content-Type '…' is
  not supported`.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Observations come from the bytecode of spring-webmvc,
spring-web, spring-context and spring-beans 7.0.9, the versions of Spring
Boot 4.1.1, and from the red runs of the tests.

## Decisions

### A: one global handler

`InvalidRequestAdvice`, a `@RestControllerAdvice`, answers 400
`{"error":"invalid_request"}` in `application/json` for
`HttpMessageNotReadableException`, `HttpMediaTypeNotSupportedException` and
`MethodArgumentNotValidException`. It writes nothing to the logs, not even the
exception type, and takes no exception parameter, so its message cannot be
logged or returned by mistake.

### B: the resolver above WARN, as defence in depth

`application.yml` sets
`org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver`
to `ERROR`. It covers the exceptions that A does not handle and whose message
may quote a client value, such as a method token or a converted value.
`ExceptionResolverLoggingLevelGuardTest` starts the production configuration
and checks that the effective level stays strictly above WARN.

### What was observed in the jars

- Logger name (`OBSERVE`, spring-webmvc 7.0.9,
  `DefaultHandlerExceptionResolver`): the resolver names its WARN logger after
  its own class, so the logger is
  `org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver`.
- Text (`OBSERVE`, spring-webmvc 7.0.9, `AbstractHandlerExceptionResolver`):
  the WARN line is `Resolved [<exception>]`, with the whole exception message,
  not truncated, newlines replaced.
- DEBUG only (`OBSERVE`, spring-webmvc 7.0.9, `DefaultHandlerExceptionResolver`):
  `NoHandlerFoundException` and `NoResourceFoundException` are written at
  DEBUG, never at WARN.
- Priority (`OBSERVE`, spring-webmvc 7.0.9, `ExceptionHandlerExceptionResolver`):
  it consults the controller class before the advices, and returns the first
  handler found. A local handler always wins over a global one.
- Order (`OBSERVE`, spring-webmvc 7.0.9, `DefaultHandlerExceptionResolver`):
  the resolver has the lowest precedence, so `ExceptionHandlerExceptionResolver`
  and its handlers run before it.
- `MethodArgumentNotValidException` is raised without Bean Validation on the
  classpath: a Spring `Validator` added by `@InitBinder` on an `@Validated`
  body is enough (`DEDUIT`, then `OBSERVE` in the red run of
  `InvalidRequestLoggingTest#rejectedValueLeaksNothing`).

## Consequences

- An unsupported Content-Type now answers 400 `invalid_request` instead of
  415 on the whole API. This is deliberate: it is the answer the login
  already gave, and the default 415 goes with a WARN that quotes the
  Content-Type, a free value sent by the client. The 405 and 406 keep their
  status: changing them would alter existing behaviours, and their WARN is
  silenced by B. No existing test expected a 415 (whole suite green).
- A validation failure is a generic 400 without any detail per field. Slice
  11d may want an error format for validation; it will be decided then.
- These 4xx no longer appear in the logs: neither the advice nor, under B,
  the resolver writes them. A client error is not a server event to
  investigate.
- The local handler of `AuthController` is removed. The login answer is
  unchanged: `LoginValidationTest` and
  `LoginRateLimitTest#unreadableBodiesTakeNoAttempt` stay green without
  change. With the local handler kept, removing the advice would no longer
  turn the login red (a local handler wins), so a single handler keeps the
  proof meaningful.
- `LIMITE`: at DEBUG, Spring MVC still quotes an unreadable body through its
  own loggers, whatever the handler. This is the limit of ADR 0012, guarded
  by `WebLoggingLevelGuardTest`.

## Mutations

The requirements, their tests and the mutations observed red are recorded
in `docs/slice10-requirements.md`, not copied here.

## Open points

- `POINT OUVERT` (slice 11d): `HandlerMethodValidationException` and
  `MethodValidationException` cannot be raised without Bean Validation, which
  is not on the classpath. If `spring-boot-starter-validation` is approved,
  add them to `InvalidRequestAdvice` with a leak test of their own.
- `POINT OUVERT`: `TypeMismatchException`, for example a path variable that
  does not convert, quotes the value sent; it is covered by B only, and is
  answered by Boot's `/error` body.
- `POINT OUVERT`: `NoResourceFoundException` and `NoHandlerFoundException`
  are written at DEBUG only, with the path; they depend on the level of
  `org.springframework.web`, kept above DEBUG by `WebLoggingLevelGuardTest`.
