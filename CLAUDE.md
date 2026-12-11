# Hubitat apps

Groovy apps for Hubitat Elevation, distributed through Hubitat Package Manager (HPM).

- `apps/schedule-manager/`: parent app (grouping only) + child app (all logic, OAuth API used by the table UI)
- `apps/automatic-timer/`
- `hpm-repository.json`: HPM repository index; each app has its own `hpm-packageManifest.json`

## Releasing an update (Hubitat Package Manager)

Users install and update these apps through HPM. HPM reads each app folder's `hpm-packageManifest.json`
(listed in `hpm-repository.json`) from `main` and offers an update when `version` changes; it then downloads the code
from the manifest's `location` URLs. Those point at files attached to the package's GitHub release (tag
`<Package_Name>_v<version>`, e.g. `Schedule_Manager_v3.9.0`), so GitHub counts downloads per release. A release is
therefore a GitHub release plus a merge to `main` with these updated together:

1. **Version number**: semantic versioning, `MAJOR.MINOR.PATCH`:
   - MAJOR: major rewrites or breaking changes (e.g. settings reset or behavior users must react to)
   - MINOR: new features
   - PATCH: bug fixes only
2. **`hpm-packageManifest.json`** in the app folder: normally only `version` and `releaseNotes` change. `releaseNotes`
   is a single-line JSON string with a `\n` before each line (see **Release notes** below for the wording), e.g.
   `"- Add X\n  - Detail about X\n- Fix Y"`. It replaces the previous release's notes; it isn't appended to them. The `location`s
   are set by `scripts/release.py <app folder> prepare` (step 6). Leave the other fields (ids, `dateReleased`) alone
   unless a release specifically needs them changed.
   `hpm-repository.json` only needs changing when a package is added or its description changes.
3. **Changelog comment** at the top of the app's main `.groovy` file: append an entry for the new version.
   It's the running history of all releases. Follow the existing format:
   ```
    *  3.9.0 - 2026-12-10 - First change
    *                       - Detail about the first change
    *                     - Second change
   ```
   The lines are the release notes, word for word (see below).
4. **Version in code**, where the app shows one (Schedule Manager: `state.version` in `titleVersion()`).
5. **Docs**: the app's `README.md` (and the root `README.md` summary if the feature list changes). For Schedule
   Manager, also the in-app "Usage Notes" section in `mainPage()` when behavior visible to users changes.
6. **GitHub release**, with `scripts/release.py` (run with `--dry-run` first to preview):
   - `scripts/release.py apps/<app> prepare` points the manifest's `location`s at the new version's release. Commit
     and push it with the rest of the release.
   - `scripts/release.py apps/<app> publish` creates the release from HEAD (which must be pushed and clean), attaches
     the committed code files and the manifest's release notes, then downloads each file back to check it. Run it on
     the commit that will be merged, **before** merging: once the manifest is on `main`, HPM installs and updates
     fail until the release exists. Merge commits keep that commit on `main`'s history.
   - `scripts/release.py apps/<app> counts` shows downloads per release. HPM downloads every file once per install,
     update or repair, so read one file's count (the child app's).

**Release notes** are written once and used word for word in three places: the changelog entry, the manifest's
`releaseNotes` (which `publish` also uses for the GitHub release), and the PR description (one `## <App> <version>`
list per app, after any `Closes #N` line; nothing else in the PR body). Style:
- One bulleted list per app of the new features and fixes, written for users and kept high level: what they can do
  now, not how it works.
- A sub-bullet (indented two spaces) only for information that matters to users about that item, e.g. an option they
  might miss or that existing settings carry over. Most items have none.
- Example:
  ```
  - Dimmer schedules can set a color temperature or color on lights that support it
    - Optional fade from a start level (or the light's current level) over a set time, with an option to skip it if the light is already on or off
  - Popups scroll when they're taller than the window, so Save stays reachable
  ```
- Fixes to features that haven't been released yet aren't separate items; fold them into the feature.

## Testing: there is a harness

`apps/schedule-manager/test/` has an end-to-end harness that runs against a real hub. Read
`apps/schedule-manager/test/README.md` before testing. In short: build a test copy of the child app with
`harness/build_test_app.py`, install it as separate app code, then run `tests/api_test.py` and `tests/ui_popup_test.js`.
Use it for any change to the child app, and extend it (suites, test driver commands) alongside new features.
When a release changes inputs or the shape of saved state, also run the upgrade test in that README (old release ->
new code on the same app code entry, the way HPM updates).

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
- Input type `capability.*` lists every device. Changing an existing input's capability type (e.g. a capability list
  to `capability.*`) keeps the devices users already selected; verified with the upgrade test.
- A `time` input is stored as text with the UTC offset of the day it was saved (`"2026-07-10T05:00:00.000-0700"`).
  Read the clock time from the text; converting it with `toDateTime()` moves it by an hour after a DST change. The
  hub re-bases a value to the current offset when it's saved, so a test can't plant a stale offset via settings.
- Hubitat's dark mode sets `data-hubitat-theme="dark"` on `<html>` (theme can be forced with `?theme=dark` in the URL).
  Schedule Manager's colors are CSS variables (`--sm-*`) defined in `loadThemeCSS()` with light and dark values; use
  them instead of hard-coded colors in new table cells, popups and inline styles.
