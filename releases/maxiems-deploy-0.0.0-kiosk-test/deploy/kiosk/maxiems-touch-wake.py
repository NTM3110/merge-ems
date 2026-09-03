#!/usr/bin/env python3
"""Wake the GNOME display after a double tap on a touchscreen."""

from pathlib import Path
import os
import subprocess
import sys
import time

import evdev


DOUBLE_TAP_INTERVAL_SECONDS = 0.5
REQUIRED_TAPS = 2
LOG_FILE = Path.home() / ".local" / "share" / "maxiems-touch-wake.log"


def log(message):
    entry = f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] {message}"
    print(entry, flush=True)
    try:
        LOG_FILE.parent.mkdir(parents=True, exist_ok=True)
        with LOG_FILE.open("a", encoding="utf-8") as output:
            output.write(entry + "\n")
    except OSError:
        pass


def find_touch_device():
    for path in evdev.list_devices():
        device = evdev.InputDevice(path)
        if any(name in device.name.lower() for name in ("touch", "screen", "ts")):
            return device.path
    return None


def wake_screen():
    environment = os.environ.copy()
    environment.setdefault("DISPLAY", ":0")
    log("Double tap detected; requesting display wake.")
    subprocess.run(
        [
            "dbus-send",
            "--session",
            "--dest=org.gnome.ScreenSaver",
            "--type=method_call",
            "/org/gnome/ScreenSaver",
            "org.gnome.ScreenSaver.SetActive",
            "boolean:false",
        ],
        env=environment,
        check=False,
    )


def main():
    device_path = find_touch_device()
    if not device_path:
        log("No touchscreen input device was found.")
        return 1

    log(f"Monitoring touchscreen device {device_path}.")
    device = evdev.InputDevice(device_path)
    last_tap = 0.0
    taps = 0
    for event in device.read_loop():
        if event.type != evdev.ecodes.EV_KEY or event.code != evdev.ecodes.BTN_TOUCH or event.value != 1:
            continue
        now = time.monotonic()
        taps = taps + 1 if now - last_tap < DOUBLE_TAP_INTERVAL_SECONDS else 1
        last_tap = now
        if taps >= REQUIRED_TAPS:
            wake_screen()
            taps = 0
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as error:
        log(f"Touch wake service failed: {error}")
        raise
