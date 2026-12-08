# Hubitat apps

Groovy apps for Hubitat Elevation, distributed through Hubitat Package Manager (HPM).

- `apps/schedule-manager/`: parent app (grouping only) + child app (all logic, OAuth API used by the table UI)
- `apps/automatic-timer/`
- `hpm-repository.json`: HPM repository index; each app has its own `hpm-packageManifest.json`

## Releasing a Schedule Manager change

Update all of these together:
- Changelog block at the top of `schedule-manager-child.groovy` and `state.version` in `titleVersion()`
- `apps/schedule-manager/hpm-packageManifest.json`: `version`, `dateReleased`, `releaseNotes`
- `apps/schedule-manager/README.md` (and the root `README.md` summary if the feature list changes)
- The in-app "Usage Notes" section in `mainPage()` when behavior visible to users changes

## Testing: there is a harness

`apps/schedule-manager/test/` has an end-to-end harness that runs against a real hub. Read
`apps/schedule-manager/test/README.md` before testing. In short: build a test copy of the child app with
`harness/build_test_app.py`, install it as separate app code, then run `tests/api_test.py` and `tests/ui_popup_test.js`.
Use it for any change to the child app, and extend it (suites, test driver commands) alongside new features.

Hub safety:
- Never install test builds over app code that real instances use. The `evcallia` and `evcallia-dev` namespaces
  hold real installs; the harness uses `evcallia.smtest`.
- Use virtual devices and the SM Test Actuator driver for tests, never real devices.
- Hub-specific values (hub address, app ids, tokens) belong in the git-ignored `test/config.json`, never in the repo.

Deploying with the Hubitat MCP server: the hub UI needs a login, but the hub can fetch from this machine. Serve
a folder containing only the files to install with `python3 -m http.server <port> --bind <LAN ip>` (don't serve the
repo root; it would expose `.git`). Then use `importUrl` with `hub_create_app` / `hub_update_app` / `hub_create_driver`.
A test instance can be configured with `hub_set_native_app(operation: "update")`, and the OAuth API works
without a login.

## Hubitat Groovy gotchas (learned the hard way)

- In an API mapping handler the **return value is the response**. `render(...)` followed by a bare `return`
  sends an empty body; use `return render(...)`.
- The sandbox rejects some reflection, e.g. `getClass()`. Prefer `instanceof` checks. Calling commands by name
  with `device."$name"(args...)` is allowed.
- Groovy promotes both branches of `cond ? (int) x : longValue` to `long`. Use `if`/`else` when the exact boxed type
  matters (drivers may declare `Integer` parameters).
- `Command.getParameters()` returns maps with `name` (a trailing `*` means required), `type`, `constraints`
  (List **or** Map of value to label for ENUM; NUMBER params sometimes carry junk `["NUMBER"]`), `range` ("min..max"),
  and `description`. A driver can declare the same command twice (capability + custom).
- Device commands invoked from an app run asynchronously; poll attributes rather than reading them immediately.
- The child app's JavaScript lives inside Groovy GStrings: escape `$` as `\$` and avoid JS template literals unless
  escaped.
- Input type `capability.*` lists every device.
