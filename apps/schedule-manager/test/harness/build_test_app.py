#!/usr/bin/env python3
"""Build a TEST COPY of the Schedule Manager child app with the test harness injected.

The copy is renamed into its own namespace, made standalone (no parent app needed),
and logs its OAuth token. Install it as a separate app code entry; never over the
released app.

Usage: python3 build_test_app.py [--namespace evcallia.smtest] [--out PATH]
"""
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


def build(namespace):
    if namespace in FORBIDDEN_NAMESPACES:
        sys.exit(f"build_test_app: refusing namespace {namespace!r}; it is used by real installs.")
    s = open(CHILD).read()
    mappings, methods = harness_parts()
    s = replace_once(s, 'name: "Schedule Manager (Child App)",', 'name: "Schedule Manager (Child App) TEST",')
    s = replace_once(s, '    namespace: "evcallia",\n', f'    namespace: "{namespace}",\n')
    s = replace_once(s, '    parent: "evcallia:Schedule Manager",\n', '')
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
    args = parser.parse_args()
    out = os.path.normpath(args.out)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    source = build(args.namespace)  # build first so a refusal never truncates an existing build
    with open(out, "w") as f:
        f.write(source)
    print(out)


if __name__ == "__main__":
    main()
