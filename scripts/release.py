#!/usr/bin/env python3
"""Publish a package's code as a GitHub release so HPM downloads it from there (and GitHub counts the downloads).

HPM reads each package's hpm-packageManifest.json from main and downloads every file from its "location". Those
locations point at files attached to the package's GitHub release, so each release:

  1. scripts/release.py apps/<package> prepare   # point the manifest's locations at this version's release
     Commit and push that change (with the version bump, release notes and changelog).
  2. scripts/release.py apps/<package> publish   # create the release from HEAD with the code files attached
     Run it on the commit that will be merged (it must be pushed), before merging to main. A manifest on main that
     points at a release that doesn't exist yet makes HPM installs and updates fail.
  3. Merge to main.

  scripts/release.py apps/<package> counts       # downloads per release (each install, update or repair)

Tags are "<Package_Name>_v<version>", e.g. Schedule_Manager_v3.9.0.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.request

ROOT = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True, check=True).stdout.strip()


def run(*cmd, check=True):
    result = subprocess.run(cmd, capture_output=True, text=True, cwd=ROOT)
    if check and result.returncode != 0:
        sys.exit(f"{' '.join(cmd)} failed:\n{result.stderr.strip()}")
    return result


def fail(message):
    sys.exit(f"error: {message}")


def load(package_dir):
    path = os.path.join(os.path.abspath(package_dir), "hpm-packageManifest.json")
    if not os.path.exists(path):
        fail(f"no hpm-packageManifest.json in {package_dir}")
    with open(path) as f:
        manifest = json.load(f)
    tag = f"{manifest['packageName'].replace(' ', '_')}_v{manifest['version']}"
    files = manifest.get("apps", []) + manifest.get("drivers", [])
    return path, manifest, tag, files


def repo_name():
    return run("gh", "repo", "view", "--json", "nameWithOwner", "--jq", ".nameWithOwner").stdout.strip()


def release_url(repo, tag, name):
    return f"https://github.com/{repo}/releases/download/{tag}/{name}"


def repo_path_for(location, package_rel):
    """The file in the repo a location refers to (both raw main URLs and release URLs end in the file name)."""
    return f"{package_rel}/{location.rsplit('/', 1)[-1]}"


def prepare(args):
    path, manifest, tag, files = load(args.package)
    repo = repo_name()
    package_rel = os.path.relpath(os.path.dirname(path), ROOT)
    with open(path) as f:
        text = f.read()
    names = set()
    for entry in files:
        name = entry["location"].rsplit("/", 1)[-1]
        if name in names:
            fail(f"two files are named {name}; release files need unique names")
        names.add(name)
        if not os.path.exists(os.path.join(ROOT, package_rel, name)):
            fail(f"{package_rel}/{name} doesn't exist")
        new = release_url(repo, tag, name)
        # Replace the URL text in place so the file's formatting stays as it is
        text = text.replace(json.dumps(entry["location"]), json.dumps(new))
        print(f"{name}: {new}")
    if [e["location"] for e in json.loads(text).get("apps", []) + json.loads(text).get("drivers", [])] != \
            [release_url(repo, tag, e["location"].rsplit("/", 1)[-1]) for e in files]:
        fail("couldn't rewrite every location in the manifest")
    if args.dry_run:
        print("(dry run: manifest not changed)")
        return
    with open(path, "w") as f:
        f.write(text)
    print(f"Updated {os.path.relpath(path, ROOT)}. Commit and push it, then run 'publish'.")


def publish(args):
    path, manifest, tag, files = load(args.package)
    repo = repo_name()
    package_rel = os.path.relpath(os.path.dirname(path), ROOT)

    if run("git", "status", "--porcelain").stdout.strip():
        fail("the working tree has uncommitted changes; the release is built from HEAD")
    sha = run("git", "rev-parse", "HEAD").stdout.strip()
    run("git", "fetch", "--quiet", "origin")
    if not run("git", "branch", "-r", "--contains", sha).stdout.strip():
        fail(f"HEAD ({sha[:7]}) isn't pushed; push it first so the tag points at a commit on GitHub")
    if run("gh", "release", "view", tag, check=False).returncode == 0:
        fail(f"release {tag} already exists")

    with tempfile.TemporaryDirectory() as tmp:
        uploads = []
        for entry in files:
            expected = release_url(repo, tag, entry["location"].rsplit("/", 1)[-1])
            if entry["location"] != expected:
                fail(f"{entry['name']} location is {entry['location']}\n  expected {expected}\n  run 'prepare' first")
            rel = repo_path_for(entry["location"], package_rel)
            content = run("git", "show", f"{sha}:{rel}").stdout  # the committed file, not what's on disk
            if manifest["version"] not in content:
                print(f"warning: {rel} doesn't mention version {manifest['version']}")
            out = os.path.join(tmp, os.path.basename(rel))
            with open(out, "w") as f:
                f.write(content)
            uploads.append(out)

        title = f"{manifest['packageName']} v{manifest['version']}"
        notes = manifest.get("releaseNotes", "")
        print(f"Release {tag} from {sha[:7]}: {', '.join(os.path.basename(u) for u in uploads)}")
        if args.dry_run:
            print("(dry run: nothing published)")
            return
        run("gh", "release", "create", tag, *uploads, "--target", sha, "--title", title, "--notes", notes)

        # Download each file the way HPM will (following GitHub's redirect) and compare it with the commit
        for entry, local in zip(files, uploads):
            with urllib.request.urlopen(entry["location"]) as response, open(local) as f:
                if response.read().decode() != f.read():
                    fail(f"{entry['location']} doesn't match the committed file")
        print(f"Published https://github.com/{repo}/releases/tag/{tag}; downloads match. Now merge to main.")


def counts(args):
    path, manifest, tag, files = load(args.package)
    prefix = f"{manifest['packageName'].replace(' ', '_')}_v"
    releases = json.loads(run("gh", "api", "--paginate", f"repos/{repo_name()}/releases").stdout)
    rows = [(r["tag_name"], {a["name"]: a["download_count"] for a in r["assets"]})
            for r in releases if r["tag_name"].startswith(prefix)]
    if not rows:
        print(f"No releases tagged {prefix}*")
    for tag_name, assets in rows:
        print(f"{tag_name:32} " + (", ".join(f"{n}: {c}" for n, c in assets.items()) or "no files attached"))
    print("Each install, update or HPM repair downloads every file once.")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("package", help="package folder, e.g. apps/schedule-manager")
    parser.add_argument("action", choices=["prepare", "publish", "counts"])
    parser.add_argument("--dry-run", action="store_true", help="show what would happen without changing anything")
    args = parser.parse_args()
    {"prepare": prepare, "publish": publish, "counts": counts}[args.action](args)


if __name__ == "__main__":
    main()
