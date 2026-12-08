# Schedule Manager Test Harness

End-to-end tests that run against a real Hubitat hub. A **test build** of the child app is
installed next to (never over) the released app. It gets a few extra API endpoints that drive
the same code paths as the UI, and a test driver records exactly what each command received.

| Suite | What it covers |
|---|---|
| `tests/api_test.py` | Command metadata, validation, saving, the table, running commands (argument types as received by the driver), copy/link, restore, Switch regression, and optionally a real scheduled run (`--cron`) |
| `tests/ui_popup_test.js` | The custom command popup: the real page script from the child app runs in jsdom against the live test instance |

Each suite resets its own fixtures, so runs are repeatable.

## Layout

```
test/
  drivers/sm-test-actuator.groovy   Test driver: commands for every parameter shape; records each call
  harness/harness.groovy            Test-only endpoints injected into the test build
  harness/build_test_app.py         Builds build/schedule-manager-child-test.groovy
  tests/api_test.py                 API + device-effect tests (Python 3.9+, stdlib only)
  tests/ui_popup_test.js            Popup tests (Node 18+, jsdom)
  config.example.json               Copy to config.json (git-ignored)
```

## Harness endpoints (test build only)

| Endpoint | Does |
|---|---|
| `POST /testButton {name}` | `appButtonHandler(name)` then `displayTable()`, the same as clicking a table button (e.g. `setCapabilityCustom|<deviceId>`, `restoreToggle|<deviceId>|<scheduleId>`, `updateButton`, `restoreStateButton`) |
| `POST /testRun {deviceId, scheduleId}` | `switchHandler()`, the same as a schedule firing |
| `POST /testReset {devices: {id: type}}` | Gives every selected device one default schedule and sets the listed types |
| `GET /testState` | `state.devices` |
| `GET /testDevice?deviceId=` | Current attributes of a selected device |

The build also logs `SMTEST_TOKEN <token>` whenever `updated()` runs.

## One-time setup

1. **Test driver:** install `drivers/sm-test-actuator.groovy` as driver code.
2. **Devices:** create four devices with the **SM Test Actuator** driver (A, B, C, D) and one **Virtual Switch**.
3. **Test build:** `python3 harness/build_test_app.py`, then install `build/schedule-manager-child-test.groovy`
   as **new** app code and enable OAuth on it. The build is renamed into the `evcallia.smtest` namespace and needs
   no parent app. The script refuses `evcallia` and `evcallia-dev`.
4. **Instance:** create an instance of *Schedule Manager (Child App) TEST* and set:
   - **Select Devices:** the Virtual Switch and actuator D
   - **Select Devices for Custom Commands:** actuators A, B, C and D (D is deliberately in both lists)
   - a name, then click **Done**
5. **Config:** copy `config.example.json` to `config.json` and fill in the hub URL, the instance's app id,
   the device ids, and the token. Find the token by searching the instance's logs for `SMTEST_TOKEN`.
6. **UI dependencies:** run `npm install` in this folder.

## Running

```
python3 tests/api_test.py              # all suites (~1 min)
python3 tests/api_test.py --cron       # also waits for a real scheduled run (~3 min)
python3 tests/api_test.py --only exec,copy
npm run test:ui
```

## After changing the child app

Rebuild (`python3 harness/build_test_app.py`), update the test app code with the new build, then run the suites.
Changes to the popup JS are picked up by `ui_popup_test.js` straight from the source, but server-side changes need
the redeploy. If `build_test_app.py` reports a missing match, the child app's structure changed; update the
replacements in the script.

When adding a feature, add fixtures to `testReset` callers and a suite to `api_test.py`. If the feature needs a
new parameter shape or command, add it to the test driver.

## Teardown

Delete the test instance, the five devices, the test app code and the test driver.
