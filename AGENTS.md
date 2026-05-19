# Redirector

Single-module Android app that redirects per-app TCP traffic through iptables DNAT → local redsocks daemon → upstream SOCKS5 proxies. Java, not Kotlin.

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
- ViewBinding enabled (generates `ActivityMainBinding`).
- RecyclerView + MaterialCardView for the app list.
- ProGuard disabled; no signing config, no lint config, no CI.
- All logging uses tag `LQQ-redirector`.

### Native Layer

- JNI native library `redirector` at `app/src/main/cpp/native-lib.cpp`, built via CMake (`app/src/main/cpp/CMakeLists.txt`).
- Two JNI methods available via `IptablesManager`:
  - `nativeExecute(String cmd)` — fork child → `ptrace(666)` (custom kernel magic number for root elevation) → `system(cmd)` → wait → return exit code
  - `nativeExecuteForOutput(String cmd)` — fork child → pipe → `ptrace(666)` → `execl("/system/bin/sh", "-c", cmd)` → capture stdout → return as string
- The ptrace magic number `666` is device-specific and must not be changed.

### Key Files

| File | Purpose |
|---|---|
| `AppInfo.java` | Model: icon, appName, packageName, version, uid |
| `AppListAdapter.java` | RecyclerView adapter with search filtering; per-app card shows redirect remark (above) + address (below), click opens picker |
| `IptablesManager.java` | Static JNI bridge; `addRule`/`removeRule`/`clearRulesForAddress`/`clearAllLocalhostRules`/`execute`/`executeForOutput` |
| `RedsocksManager.java` | Redsocks daemon lifecycle: binary extraction, SO extraction, config generation, start/stop, port reading via `-l` flag |
| `MainActivity.java` | Main screen: app list, address picker dialog, redsocks lifecycle orchestration, rule reapply on boot/resume |
| `AddressManagerActivity.java` | Dedicated CRUD activity for address list, sets `need_redsocks_restart` flag on changes |
| `native-lib.cpp` | JNI native implementation: fork+ptrace+system/execl |

### Layouts

| Layout | Description |
|---|---|
| `activity_main.xml` | Search bar + settings button + RecyclerView |
| `item_app.xml` | Card: icon, app info, redirect remark + address (clickable) |
| `activity_address_manager.xml` | Toolbar + RecyclerView |
| `item_address.xml` | Table row: address, remark, Edit/Delete icon buttons |
| `item_address_header.xml` | Column headers: Address / Remark / Actions |
| `item_address_footer.xml` | "+ Add new row" button |

### Assets

- `assets/redsocks/redsocks` — arm64 redsocks binary (user-provided)
- `assets/redsocks/libevent_core-2.1.so` — shared library dependency for redsocks (user-provided)

## Redsocks Integration

**Lifecycle (orchestrated by `MainActivity`):**

1. `onCreate()`: `RedsocksManager.extractBinary()` copies `redsocks` + `libevent_core-2.1.so` from assets to `context.getFilesDir()`
2. `onCreate()`: `syncAllRules()` runs on background thread:
   - `clearAllLocalhostRules()` — delete all iptables rules matching `to:127.0.0.1:`
   - `redsocks.stop()` — kill by PID file, clean up
   - `redsocks.generateConfig()` — write `redsocks.conf` with one `redsocks {}` block per address (`local_ip=127.0.0.1`, `local_port` omitted → kernel-assigned, `ip/port` = upstream proxy, `type=socks5`)
   - `redsocks.start()` — run binary with `export LD_LIBRARY_PATH`, `-c conf`, `-p pid`, `-l port_file`; wait 300ms, read port file
   - `reapplyAllRules()` — for each app in `app_rules`, convert address → `127.0.0.1:PORT` via `localDestination()`, add iptables DNAT rule
3. `onResume()`: if `need_redsocks_restart` flag is set (by `AddressManagerActivity`), repeat the full restart

**When user sets an app's address (picker dialog):**
- `setAppAddress()` calls `localDestination(newAddress)` to get `127.0.0.1:PORT`
- Calls `removeRule(oldDest)` then `addRule(uid, newDest)` via `IptablesManager`
- This does NOT restart redsocks; only the iptables rule changes

## Data Storage

All in `SharedPreferences("app_states")`:

| Key | Format | Description |
|---|---|---|
| `app_rules` | `{"pkg":"addr", ...}` | Per-app redirect address mapping |
| `address_data` | `[{"addr":"...","remark":"..."}, ...]` | Address list (first-run default: `127.0.0.1:16666` with remark `默认`) |
| `need_redsocks_restart` | `true` | Flag set by AddressManagerActivity, consumed by MainActivity.onResume() |

### Old format migration

`migrateIfNeeded()` in `MainActivity` converts from the old format (`active_address` + per-address `rules_{addr}` StringSets) to the current `app_rules` JSON. Runs once and removes old keys.

## Per-App Address Flow

1. `localDestination(addr)` looks up the address in `address_data` to get its index
2. `RedsocksManager.getPortForAddress(index)` returns the local port assigned by redsocks (`-l` file)
3. Falls back to returning the original `addr` if index not found or port not available
4. iptables rule: `DNAT --to-destination 127.0.0.1:PORT` (redsocks relays to the actual SOCKS5 upstream)

## Important Notes

- Third-party filter: `(ApplicationInfo.FLAG_SYSTEM) == 0` in `MainActivity.loadInstalledApps()`
- `tools:targetApi="31"` in AndroidManifest but `minSdk = 30` — minor mismatch if lint severity is raised
- `RedsocksManager.isRunning()` checks PID via `kill -0`; returns true if PID exists
- `stop()` cleans up both `redsocks.pid` and `redsocks.ports`
- The `ports` field in `RedsocksManager` is a cached array; repopulated on every `start()`
- Tests are auto-generated placeholders (`ExampleUnitTest`, `ExampleInstrumentedTest`)

## Repo state

- No commits yet (empty repo, `git init` only).
