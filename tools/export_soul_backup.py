#!/usr/bin/env python3
"""Export settings from an installed, debuggable Soul Keyboard without modifying it."""

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

PACKAGE = "com.example.myapplication"
MAX_BYTES = 16 * 1024 * 1024
SECTIONS = {
    "soul_keyboard": None,
    "soul_layout_studio": None,
    "soul_emoji": {"automatic", "page", "pagePosition", "pageOffset", "recent"},
    "soul_dictionary_bundles": None,
}
EXCLUDED_KEYS = {"dictionary_revision", "translationRetired"}


def adb_path(explicit):
    if explicit:
        return explicit
    local = os.environ.get("LOCALAPPDATA")
    candidates = [Path(os.environ[name]) for name in ("ANDROID_HOME", "ANDROID_SDK_ROOT") if os.environ.get(name)]
    if local:
        candidates.append(Path(local) / "Android" / "Sdk")
    executable = "adb.exe" if os.name == "nt" else "adb"
    for directory in candidates:
        path = directory / "platform-tools" / executable
        if path.is_file():
            return str(path)
    return shutil.which("adb") or executable


def parse_preferences(xml, allowed):
    root = ET.fromstring(xml)
    if root.tag != "map":
        raise ValueError("Invalid Android preferences file.")
    settings = {}
    for entry in root:
        name = entry.attrib["name"]
        if name in EXCLUDED_KEYS or (allowed is not None and name not in allowed):
            continue
        if entry.tag == "string":
            value = entry.text or ""
        elif entry.tag == "set":
            if any(child.tag != "string" for child in entry):
                raise ValueError("Invalid Android preference set.")
            value = sorted({child.text or "" for child in entry})
        elif entry.tag == "boolean":
            raw = entry.attrib["value"]
            if raw not in {"true", "false"}:
                raise ValueError("Invalid Android boolean preference.")
            value = raw == "true"
        elif entry.tag == "int":
            value = int(entry.attrib["value"])
        elif entry.tag in {"long", "float"}:
            value = entry.attrib["value"]
        else:
            raise ValueError("Unsupported Android preference type.")
        settings[name] = {"type": entry.tag, "value": value}
    return settings


def export(args):
    adb = [adb_path(args.adb)]
    if args.serial:
        adb += ["-s", args.serial]

    def run(*command):
        return subprocess.run(adb + list(command), check=False, capture_output=True, timeout=45)

    device = run("get-state")
    if device.returncode or device.stdout.strip() != b"device":
        raise RuntimeError("Connect one phone with USB debugging enabled and approve the phone's USB prompt. "
                           + device.stderr.decode(errors="replace").strip())

    identity = run("shell", "run-as", PACKAGE, "id")
    if identity.returncode or not identity.stdout.startswith(b"uid="):
        detail = (identity.stderr + identity.stdout).decode(errors="replace").strip()
        raise RuntimeError("Android did not grant access to the old app's data. "
                           "This method requires the installed app to be debuggable. " + detail)

    listing = run("shell", "run-as", PACKAGE, "ls", "-1", "shared_prefs")
    if listing.returncode:
        raise RuntimeError("Could not list the old app's preferences.")

    sections = dict(SECTIONS)
    if args.include_clipboard:
        sections["clipboard_history"] = {"items"}
    filenames = set(listing.stdout.decode().splitlines())
    if not {"soul_keyboard.xml", "soul_keyboard.xml.bak"} & filenames:
        raise RuntimeError("The expected Soul Keyboard settings file was not found. Open the old app settings and try again.")

    backup = {"format": "soul-keyboard-backup", "version": 1, "preferences": {}}
    for section, allowed in sections.items():
        filename = section + ".xml"
        if filename + ".bak" in filenames:
            filename += ".bak"
        if filename in filenames:
            result = run("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/" + filename)
            if result.returncode or not result.stdout:
                raise RuntimeError("Could not read " + filename)
            if len(result.stdout) > MAX_BYTES or re.search(rb"<!\s*(?:DOCTYPE|ENTITY)", result.stdout, re.I):
                raise ValueError("Unsupported preference XML: " + filename)
            backup["preferences"][section] = parse_preferences(result.stdout, allowed)
        elif section in {"soul_keyboard", "soul_layout_studio"}:
            backup["preferences"][section] = {}

    encoded = (json.dumps(backup, ensure_ascii=True, indent=2) + "\n").encode("utf-8")
    if len(encoded) > MAX_BYTES:
        raise ValueError("The backup is too large. Try again without --include-clipboard.")
    with args.output.open("xb") as output:
        try:
            output.write(encoded)
            output.flush()
        except OSError:
            output.close()
            args.output.unlink()
            raise
    print(f"Saved {args.output.resolve()}")
    print("Open the new app, then Home > Backup & restore > Restore backup.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", help="Path to adb if Android Studio's SDK or adb on PATH was not found")
    parser.add_argument("--serial", help="Device serial if more than one phone or emulator is connected")
    parser.add_argument("--output", type=Path, default=Path("Soul-Keyboard-migration.json"))
    parser.add_argument("--include-clipboard", action="store_true", help="Include saved clipboard text in the JSON")
    args = parser.parse_args()
    try:
        export(args)
    except FileExistsError:
        parser.exit(1, "The output file already exists. Use --output to choose a new filename.\n")
    except (OSError, RuntimeError, ValueError, KeyError, ET.ParseError, subprocess.TimeoutExpired) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
