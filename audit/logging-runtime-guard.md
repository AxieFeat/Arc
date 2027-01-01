# Consumer logging ownership checks

## Reproduction on the published branch

The remote fix/logging-ownership ref resolved to
[619410b299bad50427a75b9080bb8d3413513617](https://github.com/AxieFeat/Arc/commit/619410b299bad50427a75b9080bb8d3413513617),
tree `91a6b7e726fe69f1816e0d7280dbd513597b1127`. The new worktree starts at that commit.
Only the independent verification consumer, its regression harness and this audit change.
The library publications, application dependencies and Gradle convention plugins are untouched.

The previous check inspected requesters of Classic. A library could also request Core
directly without changing the resolved JAR set. A different SLF4J service could appear
alongside Classic without changing its requesters. Both cases passed the published check.
The existing guard already rejected an extra Classic requester.

## What the checks prove

* The original compile checks still require Kotlin Logging and SLF4J API and reject
  Logback. The ordinary runtime must contain a direct application request for
  logback-classic. Its only requester must be the application. Classic must directly
  request logback-core and be its only requester. The graph check follows selected
  components and ignores dependency constraints, which cannot introduce providers alone.
* checkRuntime now executes a small Kotlin entry point in a separate JVM on the
  main source set's runtime classpath. This includes application output and excludes
  Gradle's own logging stack. ServiceLoader enumerates SLF4JServiceProvider types
  before SLF4J selects a factory. The sole provider must be LogbackServiceProvider,
  its code source must be the resolved Classic JAR, and the active factory must be
  LoggerContext. The normal run task still depends on checkRuntime.
* checkNoProvider copies the runtime configuration and removes the executable's
  direct Classic declaration. Transitive requests remain eligible. The same probe
  requires zero discovered providers, absence of the Core Context class and the actual
  NOPLoggerFactory. The no-provider warning is expected in this process only.
* These checks cover JVM classpath discovery, including alternative SPI implementations.
  ServiceLoader reports distinct provider classes. It can coalesce repeated declarations
  of the same class. The check does not inventory every duplicate resource or simulate
  a module path, custom class loaders or a shaded distribution.

## Observations

The existing stageConsumer task wrote to build/consumer/repository only. All 30 pairs
of generated POM and Gradle module metadata (15 root and 15 desktop publications)
were free of ch.qos.logback. In arc-core-desktop, Kotlin Logging JVM and SLF4J API
have Maven compile scope and appear on both java-api and java-runtime library variants.
The independent consumer resolved the following ordinary minimal classpaths.

| Component | Compile | Runtime | Runtime requester |
| --- | --- | --- | --- |
| Kotlin Logging JVM | 8.0.6 | 8.0.6 | arc-core-desktop |
| SLF4J API | 2.0.19 | 2.0.20 | arc-core-desktop, Classic, OSHI core and common |
| Logback Classic | absent | 1.6.6 | application |
| Logback Core | absent | 1.6.6 | Classic |

The executable used one provider from the selected Classic JAR in both minimal and
full modes. A separate disposable build used arc-vulkan-desktop directly, removed Arc
.module files and disabled Gradle metadata redirection for the Arc repository. Both
the unbound and executable probes passed with Maven POM resolution. A further control
put slf4j-simple 2.0.20 on compileOnly. It was present on compileClasspath, absent on
runtimeClasspath and the executable passed. No broad ban on SLF4J artifacts was added.

## Regression cases

Each negative run copies the staged consumer and repository into a fresh temporary
directory. Only the desktopRuntimeElements-published dependencies of arc-core-desktop
change. The test runner requires the expected checkRuntime failure and diagnostic.
A resolution error, compilation failure or unrelated nonzero exit cannot count as success.

| Additional runtime request by arc-core-desktop | Published guard | New guard |
| --- | --- | --- |
| logback-core 1.6.6 only | Accepted | Rejected because Arc and Classic both request Core |
| slf4j-simple 2.0.20 | Accepted | Rejected after finding both LogbackServiceProvider and SimpleServiceProvider |
| logback-classic 1.6.6 | Rejected | Rejected because Arc and the root both request Classic |

The raw ZIP includes baseline.log, cases.log, normal.log, compile-only.log, pom.log,
metadata.log, the generated POM/GMM pairs and the local verification scripts.
The three failed Gradle subprocesses in cases.log are intentional. The Python process
exited successfully. SHA-256 verification matched all 825 staged repository files after
the run. Strict auditStyle reported zero findings in 1,226 Kotlin files. The standalone
consumer has no Detekt plugin. Detekt CLI 1.23.8 ran separately on LoggingProbe.kt with
the repository's shared configuration and JDK 21, with zero findings.

## Running locally

Use JDK 25 and Python 3 from the repository root. Supply the same explicit version
to the staging task and the test runner. The tested version string identifies the base
of this verification-only change.

```bash
./gradlew -Parc.localDesktop=true -Parc.consumer=true -PpublishingVersion=619410b stageConsumer
python3 verification/test_logging_consumer.py 619410b
./gradlew -Parc.localDesktop=true auditStyle -Parc.style.strict=true
```

The test runner executes checkNoProvider and checkRuntime in minimal mode and
checkRuntime with -Pfull=true before injecting the three faults. The alternative
provider test needs access to slf4j-simple 2.0.20 from Maven Central or a warm cache.
The tests ran on Linux x86-64, Gradle 9.9.4 and Temurin 25.0.5.1. They start no
graphics device. Windows, macOS, Android, Apple and Wasm targets, native drivers,
GPU rendering and the interactive Vulkan demo have no runtime qualification here.
