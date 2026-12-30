# SPDX-License-Identifier: GPL-3.0-or-later
"""Offline checks for the published Android profiles and Java input policy.

The JVM test uses synthetic devices, in-memory preferences and the production
classes. It checks the Java side of the native input plan. It does not emulate
Bluetooth, the Android event dispatcher or a running emulator core.
"""

from pathlib import Path
import subprocess
import tempfile
import unittest
from zipfile import ZipFile

TESTS = Path(__file__).resolve().parent
APP = TESTS.parent / "app"
PLAYER = APP / "src/local/brick/player"
XBOX = {(0x045E, 0x0B20), (0x045E, 0x0B13)}
SONY = {(0x054C, pid) for pid in (0x05C4, 0x09CC, 0x0CE6)}


def profiles(archive, directory):
    result = {}
    for name in archive.namelist():
        if not name.startswith(f"{directory}/android/") or not name.endswith(".cfg"):
            continue
        fields = {}
        for line in archive.read(name).decode("utf-8-sig").splitlines():
            line = line.split("#", 1)[0]
            if "=" in line:
                key, value = line.split("=", 1)
                fields[key.strip()] = value.strip().strip('"')
        if "input_vendor_id" in fields and "input_product_id" in fields:
            device = int(fields["input_vendor_id"]), int(fields["input_product_id"])
            if device in XBOX | SONY:
                if device in result:
                    raise ValueError(f"Duplicate profile for {device} in {directory}")
                result[device] = fields
    return result


class ControllerTest(unittest.TestCase):
    def test_profiles(self):
        with ZipFile(APP / "assets/runtime.zip") as archive:
            normal = profiles(archive, "autoconfig")
            letters = profiles(archive, "autoconfig-xbox-labels")
        self.assertEqual(set(normal), XBOX | SONY)
        self.assertEqual(set(letters), set(normal))
        for device in SONY:
            self.assertEqual(normal[device], letters[device], "Xbox setting changed a Sony profile")
        for device in XBOX:
            for table, buttons in [(normal, (97, 96, 100, 99)), (letters, (96, 97, 99, 100))]:
                with self.subTest(device=device, buttons=buttons):
                    pad = table[device]
                    self.assertEqual(tuple(int(pad[f"input_{k}_btn"]) for k in "abxy"), buttons)
                    self.assertEqual(pad["input_select_btn"], "109")
                    self.assertEqual(pad["input_start_btn"], "108")
                    for direction in ("up", "down", "left", "right"):
                        self.assertEqual(pad[f"input_{direction}_btn"], "h0" + direction)
                    for index, axis in enumerate("xy"):
                        self.assertEqual(pad[f"input_l_{axis}_minus_axis"], f"-{index}")
                        self.assertEqual(pad[f"input_l_{axis}_plus_axis"], f"+{index}")

    def test_player_plan(self):
        classes = [PLAYER / f"{name}.java" for name in ("PadPlan", "PadSettings", "PadLayout")]
        classes += sorted((TESTS / "pads").rglob("*.java"))
        with tempfile.TemporaryDirectory(dir=TESTS, prefix="pad-classes-") as out:
            subprocess.run(["javac", "--release", "8", "-Xlint:-options", "-encoding", "UTF-8",
                            "-d", out, *map(str, classes)], check=True)
            subprocess.run(["java", "-cp", out, "local.brick.player.PadSettingsTest"], check=True)


if __name__ == "__main__":
    unittest.main()
