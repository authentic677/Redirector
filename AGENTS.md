# Redirector

Single-module Android app that displays installed third-party apps. Java, not Kotlin.

## Build & Test

```batch
gradlew.bat assembleDebug              # debug build
gradlew.bat testDebugUnitTest           # unit tests (JVM)
gradlew.bat connectedDebugAndroidTest   # instrumented tests (device/emulator)
gradlew.bat clean                       # clean build outputs
```

- Use `gradlew.bat` (Windows), not `gradlew`.
- AGP 8.8.0 / Gradle 8.10.2 / Java 17 / compileSdk 35 / minSdk 30 / targetSdk 35.
- Version catalog at `gradle/libs.versions.toml`.

## Architecture

- Single module `:app` at `app/` — no flavors, no DI, no ViewModel/LiveData.
- Entrypoint: `app/src/main/java/com/lqq/redirector/MainActivity.java`
- Key files:
  - `AppInfo.java` — model (icon, name, package, version, uid)
  - `AppListAdapter.java` — RecyclerView adapter with search filtering; shows current redirect address per app, click opens picker dialog
  - `IptablesManager.java` — JNI bridge to native `redirector` lib; wraps `iptables -t nat -A/-D OUTPUT ... --uid-owner UID ... --to-destination ADDRESS`
  - `MainActivity.java` — loads third-party apps via `PackageManager`; manages `app_rules` JSON (pkg→addr) in SharedPreferences; per-app address picker dialog
  - `AddressManagerActivity.java` — dedicated activity for managing redirect addresses (add/edit/delete), table layout with address+remark columns
- Layouts: `activity_main.xml` (search bar + settings button + RecyclerView), `item_app.xml` (card with icon, info, clickable redirect address), `activity_address_manager.xml` (toolbar + RecyclerView), `item_address.xml` (table row with address/remark/Edit/Delete), `item_address_header.xml` (column headers), `item_address_footer.xml` (add button)
- ViewBinding enabled (generates `ActivityMainBinding`).
- RecyclerView + MaterialCardView for the app list.
- Native library `redirector` (`app/src/main/cpp/native-lib.cpp`): calls `ptrace((int)7890, getpid(), nullptr, nullptr)` to elevate to root, then runs iptables via `popen()`. Built via CMake (`app/src/main/cpp/CMakeLists.txt`).
- ProGuard disabled; no signing config, no lint config, no CI.
- Third-party filter: `(ApplicationInfo.FLAG_SYSTEM) == 0` in `MainActivity.java`.
- Per-app redirect rules stored as `app_rules` (JSON object: packageName→address) in `SharedPreferences("app_states")`. Addresses stored as `address_data` (JSON array `[{addr, remark}]`). First run creates default address `127.0.0.1:16666`.

## Repo state

- No commits yet (empty repo, `git init` only).
- Tests are auto-generated placeholders (`ExampleUnitTest`, `ExampleInstrumentedTest`).

## AndroidManifest note

`tools:targetApi="31"` declared but `minSdk = 30` — minor mismatch if lint severity is raised.
