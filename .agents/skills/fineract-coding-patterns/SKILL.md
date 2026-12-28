---
name: fineract-coding-patterns
description: Find and change server code in Apache Fineract the way the project writes it, covering how a write request travels from the REST resource to the database, which exception gives which HTTP status, error codes, dates, money, read queries and what a new endpoint needs. Use when fixing a bug, adding a validation, a business rule, a command or an endpoint in Fineract Java code, or when tracing where an API error comes from.
---

# Fineract Coding Patterns

Paths are relative to the repository root. Each rule below comes from the file named next to it;
if this skill and that source disagree, the source wins. For tables and seed rows use the
`fineract-database` skill, for tests the `fineract-testing` skill.

## Which style is this feature in?

Two styles for write requests exist side by side. Search the feature's REST resource:

| The resource uses | Style | Do |
| --- | --- | --- |
| `CommandWrapperBuilder` | Legacy, the most common | Fix bugs in place, in the legacy style. A bug fix is not a migration |
| `CommandDispatcher` | Typed, FSIP-5 | Follow `AGENTS.md`, "Command processing", and its reference implementations |

## Trace a legacy write request

Read them in this order. The example is "approve a share account":

1. Resource in `api`: turns `?command=approve` into a `CommandWrapper`. For accounts:
   `fineract-provider/src/main/java/org/apache/fineract/portfolio/accounts/api/AccountsApiResource.java`.
2. `CommandWrapperBuilder` (`fineract-core/src/main/java/org/apache/fineract/commands/service/`)
   sets the entity and action name, `SHAREACCOUNT` and `APPROVE`. Together they are the
   permission `APPROVE_SHAREACCOUNT`.
3. `PortfolioCommandSourceWritePlatformServiceImpl`, `SynchronousCommandProcessingService` and
   `CommandSourceService`, same package: check the permission and the idempotency key, store the
   command, run the handler, then roll back if a second user (checker) must approve it.
4. Handler in `handler`: found by `@CommandType(entity = "SHAREACCOUNT", action = "APPROVE")`.
   Search for that annotation to jump straight here; a few handlers use constants instead of
   literals, so search for the class name `...CommandHandler` if you find nothing.
5. Write service, `...WritePlatformService...Impl` in `service`: loads the entity through its
   `...RepositoryWrapper`, which answers 404 for an unknown id and can restrict it to the
   offices of the user; calls the validator; saves; posts journal entries and business events.
6. Validator, `...DataSerializer` or `...DataValidator` in `serialization` or `data`: checks the
   JSON. In older features, such as shares, it also changes the entity.
7. Entity in `domain`.

The classes of one feature can sit in different Gradle modules under the same package. The
share entities and handlers are in `fineract-shares`, most of their services and validators in
`fineract-provider`. Search the whole repository. Put a test in the module of the class it tests,
or beside the existing tests of that class.

## Which error to throw

First look for a guard of the same kind in the feature, and copy its exception and the format of
its code: clients depend on the codes. The table is for a feature that has none. Exception types
are in `fineract-core/src/main/java/org/apache/fineract/infrastructure/core/exception/`.

| Situation | Throw | Status |
| --- | --- | --- |
| Wrong input | `PlatformApiDataValidationException`, built with `DataValidatorBuilder` | 400 |
| Wrong input in the typed style | Jakarta annotations on the request, see below | 400 |
| Wrong state for the command | Shares and savings: as wrong input. Loans, clients and groups: as a business rule | 400 or 403 |
| A business rule forbids it | A subclass of `AbstractPlatformDomainRuleException`, or `GeneralPlatformDomainRuleException` | 403 |
| Unknown id | A subclass of `AbstractPlatformResourceNotFoundException` | 404 |

`DataValidatorBuilder` builds the code. `failWithCode` includes the parameter,
`validation.msg.<resource>.<parameter>.<rule>`. For a rule about the whole entity use
`failWithCodeNoParameterAddedToErrorCode`, which gives `validation.msg.<resource>.<rule>`:

```java
final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("sharesaccount");
if (!account.status().equals(ShareAccountStatusType.ACTIVE.getValue())) {
    baseDataValidator.failWithCodeNoParameterAddedToErrorCode("is.not.in.active.state");
}
if (!dataValidationErrors.isEmpty()) {
    throw new PlatformApiDataValidationException(dataValidationErrors);
}
```

Throw before you change the entity. The builder only collects errors; without the final `if`, or
`throwValidationErrors()`, nothing is refused.

In the typed style, put `@Valid` on the request parameter of the REST method, as in
`fineract-accounting/src/main/java/org/apache/fineract/accounting/closure/api/GLClosuresApiResource.java`.
On a service method alone it does nothing, and the constraints are never checked. An `id` that the
method takes from the path is still empty at that moment, so do not put `@NotNull` on it. The
messages are in `fineract-validation/src/main/resources/ValidationMessages.properties`.

## Rules of the domain

1. Today is `DateUtils.getBusinessLocalDate()`, never `LocalDate.now()`. Timestamps for auditing
   are `DateUtils.getAuditOffsetDateTime()`. Compare dates with `DateUtils.isBefore`, `isAfter`
   and `isEqual`. They accept null and order it first, so check a mandatory date for null yourself.
2. Money is `Money.of(currency, amount)`. For plain `BigDecimal` division use
   `MoneyHelper.getMathContext()`. Compare with `compareTo`, not `equals`.
3. A JPA collection held in a `Set` has no usable order, even with `@OrderBy`. Pick "the latest"
   with a comparator.
4. When two commands undo each other (approve and undo, purchase and redeem), compare what each
   one changes: totals on the parent product, journal entries, charges. The missing half is a
   common source of bugs.
5. The same calculation often exists on the entity and on its `...Data` class for reading. Fix
   both, or the API shows one value and charges another.
6. A field that a typed request does not declare is ignored without an error. After a migration
   from `JsonCommand`, compare the request class with the parameters the old code read.

## Read requests

Leave an existing `JdbcTemplate` query in its style for a small fix, and bind every value with
`?`. Write a new query with QueryDSL `SQLQueryFactory`, as in
`fineract-accounting/src/main/java/org/apache/fineract/accounting/closure/service/GLClosureReadPlatformServiceImpl.java`.

## A new or changed endpoint also needs

- A permission row for the action, and in the legacy style one for its `_CHECKER`
  (`fineract-database` skill).
- Swagger annotations. The published types must match what the server sends: the generated
  clients, and the integration tests through them, are built from them. CI refuses a change that
  breaks the published API (`.github/workflows/verify-api-backward-compatibility.yml`).
- The description in `fineract-provider/src/main/resources/static/legacy-docs/apiLive.htm`
  (`.github/pull_request_template.md`).
- In the typed style: a rule in
  `fineract-provider/src/main/java/org/apache/fineract/infrastructure/core/config/ApiAuthorizationRules.java`,
  where the first match wins (`ApiAuthorizationCoverageTest` finds unprotected endpoints; for
  `?command=` use `commandRule`), and the
  `resilience4j.retry.instances.<name>` properties for the handler's `@Retry(name = ...)` in
  `fineract-provider/src/main/resources/application.properties`.

## Before you finish

Search for every caller of a method you change, `.feature` files included. New Java files need
the ASF license header. `./gradlew spotlessApply` formats the code and orders the imports.
