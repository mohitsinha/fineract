---
name: fineract-running
description: Build Apache Fineract from source, start a local server on PostgreSQL, and call its REST API with curl. Use when building or starting Fineract locally or in a container, reproducing a bug over HTTP, or when a build or start fails with "Java heap space", "couldn't find matching tag in shallow git repository", "Could not find a valid Docker environment", "Unsupported class file major version", a refused database connection or HTTP 429 from Maven Central.
---

# Running Fineract

Paths are relative to the repository root. Each rule below comes from the file named next to
it; if this skill and that source disagree, the source wins. To run test suites, use the
`fineract-testing` skill.

## Before the first build

| You need | Why | If it is missing |
| --- | --- | --- |
| JDK 25 as `JAVA_HOME` | `CONTRIBUTING.md`, "Integration tests" | `Unsupported class file major version`, or no matching toolchain |
| A running Docker daemon | `:fineract-querydsl:querydslCodegen` starts a `postgres:17-alpine` container to generate the QueryDSL classes, and every module that uses them waits for it (`fineract-querydsl-gradle-plugin/src/main/java/org/apache/fineract/querydsl/QuerydslCodegenPlugin.java`) | `Could not find a valid Docker environment`. "Docker is not required" in `CONTRIBUTING.md` is about the server, not the build |
| Git tags | The version is read from the nearest tag | `couldn't find matching tag in shallow git repository`: run `git fetch --tags --shallow-since=<date before the last release>` against apache/fineract, or `--unshallow` |
| Memory | `gradle.properties` asks for a 12 GB heap | See "Memory" |

### Memory

`~/.gradle/gradle.properties` overrides the file in the repository. When you set
`org.gradle.jvmargs` there, copy the whole line and change only `-Xmx`: the `--add-exports`
flags on it are needed.

- 4 GB is enough for compiling, single test classes and `bootJar`. The whole
  `:fineract-provider:test` can end with `Could not complete execution for Gradle Test Executor`
  and `Java heap space`. That is not a test failure: the test process has its own limit, 2 GB in
  `fineract-provider/build.gradle`. Raise it without editing the project, with a file `heap.gradle`
  outside the repository and `./gradlew -I heap.gradle :fineract-provider:test`:

  ```groovy
  allprojects { tasks.withType(Test).configureEach { doFirst { maxHeapSize = '5g' } } }
  ```

- Generating the API clients (`buildJavaSdk`) needs 8 GB or more
  (`.github/scripts/gradle-memory-budget.sh`). `:integration-tests` needs those clients. Stop
  the server first, generate them once, then skip them with
  `-x :fineract-client:buildJavaSdk -x :fineract-client-feign:buildJavaSdk` until the API changes.
- `./gradlew --stop` frees the memory of the daemon before you start a server.

## Start a server

1. Set `JAVA_HOME` to a JDK 25, then start PostgreSQL on port 5432 with a superuser `root`, password `postgres`; these are the
   defaults of `fineract-provider/build.gradle`. For a PostgreSQL installed on the machine, create
   the role and a database of the same name. The Gradle tasks below connect to that database, and
   fail with `database "root" does not exist` without it:

   ```bash
   sudo -u postgres psql -c "CREATE ROLE root SUPERUSER LOGIN PASSWORD 'postgres'" -c "CREATE DATABASE root OWNER root"
   ```

2. Create the two databases. The server creates the tables when it starts.

   ```bash
   ./gradlew createPGDB -PdbName=fineract_tenants
   ./gradlew createPGDB -PdbName=fineract_default
   ```

3. Build the jar and start it:

   ```bash
   ./gradlew :fineract-provider:bootJar -x test
   SPRING_PROFILES_ACTIVE=test "$JAVA_HOME/bin/java" -Xmx2g -jar fineract-provider/build/libs/fineract-provider-*-SNAPSHOT.jar > /tmp/fineract.log 2>&1 &
   echo $! > /tmp/fineract.pid
   ```

   Stop it with `kill "$(cat /tmp/fineract.pid)"`.

   `./gradlew :fineract-provider:devRun` also works, but keeps the Gradle daemon in memory
   beside the server.

4. Wait for `FINERACT IS READY` in the log, about one minute on an empty database. If the
   process ends first, the first `Caused by` in the log is the reason.

   ```bash
   curl -k https://localhost:8443/fineract-provider/actuator/health
   ```

After a code change, stop the server, run `bootJar` again and start the new jar. To compare
with the code before your change, keep a copy of the jar you built first.

To start from an empty database, stop the server, then run `dropPGDB` and `createPGDB` for both
databases. This deletes all local data.

## Call the API

Every request needs the user, the tenant header and, with a body, the content type. The local
certificate is self-signed, hence `-k`; use it for localhost only.

```bash
api() { curl -sk -u mifos:password -H 'Fineract-Platform-TenantId: default' \
  -H 'Content-Type: application/json' -w '\nHTTP %{http_code}\n' -X "$1" "https://localhost:8443/fineract-provider/api/v1$2" ${3:+-d "$3"}; }

api POST /clients '{"officeId":1,"legalFormId":1,"firstname":"Ada","lastname":"Test","active":true,
  "activationDate":"01 January 2026","dateFormat":"dd MMMM yyyy","locale":"en"}'
```

1. A body with a date needs `dateFormat` and `locale`; a body with a number needs `locale`.
   In a nested array, such as the `marketPricePeriods` of a share product, each element needs
   its own.
2. The answer to a write holds the new id in `resourceId`. In an error answer, read
   `errors[].userMessageGlobalisationCode`, which names the rule that failed.
3. State changes are `POST /<resource>/<id>?command=<name>`, for example
   `?command=approve`. The names are in the resource class under `api`.
4. The business date is off by default. To test a given day, enable it before you set it:

   ```bash
   api PUT /configurations/name/enable-business-date '{"enabled":true}'
   api POST /businessdate '{"type":"BUSINESS_DATE","date":"10 January 2026","dateFormat":"dd MMMM yyyy","locale":"en"}'
   ```

   Disable it again with `{"enabled":false}` before you run integration tests against the same
   server.
5. Field names are in `/fineract-provider/swagger-ui/index.html` and in
   `fineract-provider/src/main/resources/static/legacy-docs/apiLive.htm`. The code decides if
   they differ.

## Other failures

- HTTP 429 from Maven Central: too many parallel downloads. Wait a minute and run again with
  `--max-workers=2`. Finished downloads are kept. A Checkstyle, SpotBugs or RAT task that fails
  this way has not checked anything.
- A piped build hides its result: `./gradlew ... | tail` exits 0 when the build fails.
  Write to a file and check the exit code of `gradlew`.
