# Schedule Manager Test Harness

End-to-end tests that run against a real Hubitat hub. A **test build** of the child app is
installed next to (never over) the released app. It gets a few extra API endpoints that drive
the same code paths as the UI, and a test driver records exactly what each command received.

| Suite | What it covers |
|---|---|
| `tests/api_test.py` | Command metadata, validation, saving, the table, running commands (argument types as received by the driver), blank optional parameters, copy/link (including changing a linked command), restore (including type changes through Custom), mode restrictions and "only restore when coming from an unselected mode" (simulated mode events; the hub's mode is never changed), Button/Lock/Door popups, Switch regression, dimmer color temperature/color and fades (`light`, `fade`, `lightcopy`), activation switches, including the 3.8.0 single-switch setting (`activation`), the time window, including sunrise/sunset ends and mode-change restores (`timewindow`), and optionally a real scheduled run (`--cron`) |
| `tests/ui_popup_test.js` | The custom command, button action, lock/door action, light settings (level/color/fade), type-change confirmation and copy "skipped targets" popups: the real page script from the child app runs in jsdom against the live test instance |

Each suite resets its own fixtures, so runs are repeatable.

## Layout

```
test/
  drivers/sm-test-actuator.groovy   Test driver: commands for every parameter shape; records each call
  drivers/sm-test-min-dimmer.groovy Test driver: a dimmer with a minimum level (setLevel(1..9) reports 10)
  harness/harness.groovy            Test-only endpoints injected into the test build
  harness/build_test_app.py         Builds build/schedule-manager-child-test.groovy
  tests/api_test.py                 API + device-effect tests (Python 3.9+, stdlib only)
  tests/ui_popup_test.js            Popup tests (Node 18+, jsdom)
  config.example.json               Copy to config.json (git-ignored)
```

## Harness endpoints (test build only)

| Endpoint | Does |
|---|---|
| `POST /testButton {name}` | `appButtonHandler(name)` then `displayTable()`, the same as clicking a table button (e.g. `setCapabilityCustom\|<deviceId>`, `restoreToggle\|<deviceId>\|<scheduleId>`, `updateButton`, `restoreStateButton`) |
| `POST /testRun {deviceId, scheduleId}` | `switchHandler()`, the same as a schedule firing |
| `POST /testReset {devices: {id: type}}` | Gives every selected device one default schedule. Listed devices get the given type; the rest get the type the app infers for a newly selected device |
| `GET /testState` | `state.devices` |
| `GET /testDevice?deviceId=` | Current attributes of a selected device |
| `POST /testSettings {settings: {name: {value, type}}, updated, clearState, read}` | Removes the `clearState` state keys (e.g. a one-time migration flag), then `app.updateSetting` for each setting (a null value removes it), then optionally `updated()`. Returns those settings and any named in `read`, plus the hub's modes and current mode |
| `POST /testDeviceCommand {deviceId, command, args}` | Runs a command on a selected device (e.g. turning a light off during a fade) |
| `GET /testFades` | `atomicState.fades`, the fades in progress |
| `GET /testTimeWindow` | The time window check (`problem`, null inside the window), with the hub's current minute of the day and today's sunrise/sunset; `?timeInput=` also returns the minute the app reads from a saved time value |
| `POST /testModeChange {mode}` | `handleModeChange()` with a simulated mode event; the hub's real mode is not changed. Returns the previous mode the app had recorded. `updated()` re-records the hub's real mode, so don't call it between simulated changes |

The build also logs `SMTEST_TOKEN <token>` whenever `updated()` runs.

## One-time setup

1. **Test drivers:** install `drivers/sm-test-actuator.groovy` and `drivers/sm-test-min-dimmer.groovy` as driver code.
2. **Devices:** create four devices with the **SM Test Actuator** driver (A, B, C, D), one **Virtual Switch**, one
   **Virtual Button**, one **Virtual Lock**, one **Virtual Garage Door Controller**, one **Virtual RGBW Light**,
   one **Virtual Dimmer**, one **Virtual Color Temperature Light** and one device with the **SM Test Min Dimmer**
   driver.
   The test driver deliberately has no supported type (no Switch, Lock, etc.), so it starts as Custom. It declares
   `on()` (but not `off()` or the Switch capability) so a Custom schedule can be linked between it and the switch.
3. **Test build:** `python3 harness/build_test_app.py`, then install `build/schedule-manager-child-test.groovy`
   as **new** app code and enable OAuth on it. The build is renamed into the `evcallia.smtest` namespace and needs
   no parent app. The script refuses `evcallia` and `evcallia-dev`.
4. **Instance:** create an instance of *Schedule Manager (Child App) TEST*, give it a name, select all twelve
   devices under **Select Devices**, and click **Done**.
5. **Config:** copy `config.example.json` to `config.json` and fill in the hub URL, the instance's app id,
   the device ids, and the token. Find the token by searching the instance's logs for `SMTEST_TOKEN`.
6. **UI dependencies:** run `npm install` in this folder.

## Running

```
python3 tests/api_test.py              # all suites (~6 min; the fade suite waits for real fades)
python3 tests/api_test.py --cron       # also waits for a real scheduled run (~3 min)
python3 tests/api_test.py --only exec,copy
npm run test:ui
```

## After changing the child app

Rebuild (`python3 harness/build_test_app.py`), update the test app code with the new build, then run the suites.
Changes to the popup JS are picked up by `ui_popup_test.js` straight from the source, but server-side changes need
the redeploy. If `build_test_app.py` reports a missing match, the child app's structure changed; update the
replacements in the script.

jsdom doesn't implement `innerText`; the page sets labels with it, so read `textContent || innerText` in UI assertions.

When adding a feature, add fixtures to `testReset` callers and a suite to `api_test.py`. If the feature needs a
new parameter shape or command, add it to the test driver.

## Upgrade test (when a release changes inputs or saved state)

Checks that settings from an older release survive the new code, e.g. after an input's type changes.

```
python3 harness/build_test_app.py --ref main --no-harness --name "UPGRADE TEST" --out build/upgrade-old.groovy
python3 harness/build_test_app.py --name "UPGRADE TEST" --out build/upgrade-new.groovy
```

1. Install `upgrade-old.groovy` as new app code, enable OAuth, and configure an instance the way users would have
   (select devices, set up schedules).
2. Update **that same app code** with `upgrade-new.groovy` without pressing Done. This is what an HPM update does.
   Open the instance and check its selections and table are intact.
3. Press **Done**, then use the harness endpoints (token from the `SMTEST_TOKEN` log line) to check `testState`
   and run a schedule with `testRun`.
4. Delete the upgrade instance and its app code.

## Teardown

Delete the test instance, the twelve devices, the test app code and the test drivers.
