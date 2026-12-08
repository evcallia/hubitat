#!/usr/bin/env python3
"""Build a TEST COPY of the Schedule Manager child app with the test harness injected.

The copy is renamed into its own namespace, made standalone (no parent app needed),
and logs its OAuth token. Install it as a separate app code entry; never over the
released app.

Usage: python3 build_test_app.py [--namespace evcallia.smtest] [--out PATH]

Upgrade testing (do settings from an older release survive the new code?):
  python3 build_test_app.py --ref main --no-harness --name "UPGRADE TEST" --out build/upgrade-old.groovy
  python3 build_test_app.py --name "UPGRADE TEST" --out build/upgrade-new.groovy
Install the first as new app code, configure an instance, then update that same app code
with the second and check the instance through the harness endpoints.
"""
import subprocess
import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
APP_DIR = os.path.normpath(os.path.join(HERE, "..", ".."))
CHILD = os.path.join(APP_DIR, "schedule-manager-child.groovy")
HARNESS = os.path.join(HERE, "harness.groovy")
DEFAULT_OUT = os.path.join(HERE, "..", "build", "schedule-manager-child-test.groovy")

# Namespaces that hold real installs; a test build must never use them.
FORBIDDEN_NAMESPACES = {"evcallia", "evcallia-dev"}


def replace_once(text, old, new):
    count = text.count(old)
    if count != 1:
        sys.exit(f"build_test_app: expected exactly one match for {old!r}, found {count}. "
                 "The child app changed; update build_test_app.py.")
    return text.replace(old, new)


def harness_parts():
    text = open(HARNESS).read()
    mappings = text.split("// @@MAPPINGS", 1)[1].split("// @@METHODS", 1)[0].strip("\n")
    methods = text.split("// @@METHODS", 1)[1].strip("\n")
    return mappings, methods


def read_source(ref):
    if not ref:
        return open(CHILD).read()
    repo_path = os.path.relpath(CHILD, subprocess.check_output(
        ["git", "rev-parse", "--show-toplevel"], cwd=HERE, text=True).strip())
    return subprocess.check_output(["git", "show", f"{ref}:{repo_path}"], cwd=HERE, text=True)


def build(namespace, ref=None, harness=True, name="TEST"):
    if namespace in FORBIDDEN_NAMESPACES:
        sys.exit(f"build_test_app: refusing namespace {namespace!r}; it is used by real installs.")
    s = read_source(ref)
    s = replace_once(s, 'name: "Schedule Manager (Child App)",', f'name: "Schedule Manager (Child App) {name}",')
    s = replace_once(s, '    namespace: "evcallia",\n', f'    namespace: "{namespace}",\n')
    s = replace_once(s, '    parent: "evcallia:Schedule Manager",\n', '')
    if not harness:
        return s
    mappings, methods = harness_parts()
    s = replace_once(s, 'mappings {\n', 'mappings {\n    // ===== TEST HARNESS (test build only) =====\n' + mappings + '\n\n')
    s = replace_once(s, "def updated() {  // runs every 'Done' on already installed app",
                     "// ===== TEST HARNESS (test build only) =====\n" + methods +
                     "\n\ndef updated() {  // runs every 'Done' on already installed app")
    s = replace_once(s, "    if (!state.accessToken) {\n        createAccessToken()\n    }\n}",
                     "    if (!state.accessToken) {\n        createAccessToken()\n    }\n"
                     "    log.info \"SMTEST_TOKEN ${state.accessToken}\"\n}")
    return s


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--namespace", default="evcallia.smtest")
    parser.add_argument("--out", default=DEFAULT_OUT)
    parser.add_argument("--ref", help="build from this git ref (e.g. main, a tag) instead of the working tree")
    parser.add_argument("--no-harness", action="store_true", help="rename only; for an old release in upgrade tests")
    parser.add_argument("--name", default="TEST", help="suffix for the app name; use a distinct one per app code entry")
    args = parser.parse_args()
    out = os.path.normpath(args.out)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    source = build(args.namespace, args.ref, not args.no_harness, args.name)  # build first so a refusal never truncates an existing build
    with open(out, "w") as f:
        f.write(source)
    print(out)


if __name__ == "__main__":
    main()
