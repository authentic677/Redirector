# Redirector

Minimal single-module Android app with JNI native code. Java, not Kotlin.

## Build & Test

```batch
gradlew.bat assembleDebug          # debug build
gradlew.bat testDebugUnitTest       # unit tests (JVM)
gradlew.bat connectedDebugAndroidTest  # instrumented tests (device/emulator)
gradlew.bat externalNativeBuildDebug   # compile C++ only
gradlew.bat clean                    # clean build outputs
```

- Use `gradlew.bat` (Windows), not `gradlew`.
- AGP 8.8.0 / Gradle 8.10.2 / Java 11 / compileSdk 35 / minSdk 30 / targetSdk 35.
- Version catalog at `gradle/libs.versions.toml`.

## Architecture

- Single module `:app` at `app/` — no libraries, no flavors, no DI, no ViewModel/LiveData.
- Entrypoint: `app/src/main/java/com/lqq/redirector/MainActivity.java`
- Native lib `redirector` built via CMake (`app/src/main/cpp/`), loaded with `System.loadLibrary("redirector")`.
- ViewBinding enabled (generates `ActivityMainBinding`).
- ProGuard disabled; no signing config, no lint config, no CI.

## Repo state

- No commits yet (empty repo, `git init` only).
- Tests are auto-generated placeholders (`ExampleUnitTest`, `ExampleInstrumentedTest`).

## AndroidManifest note

`tools:targetApi="31"` declared but `minSdk = 30` — minor mismatch if lint severity is raised.
