# hubitat

[![Schedule Manager lifetime downloads since v3.9.0](https://img.shields.io/github/downloads/evcallia/hubitat/schedule-manager-child.groovy?displayAssetName=false&label=Schedule%20Manager%20lifetime%20downloads%20since%20v3.9.0)](https://github.com/evcallia/hubitat/releases)
[![Automatic Timer lifetime downloads since v1.1.1](https://img.shields.io/github/downloads/evcallia/hubitat/automatic-timer-child.groovy?displayAssetName=false&label=Automatic%20Timer%20lifetime%20downloads%20since%20v1.1.1)](https://github.com/evcallia/hubitat/releases)

Repo for any custom Hubitat apps, drivers, etc.

Feel free to use anything in this repo, but note that I take no responsibility/liability for anything you choose to use.

I have tested using my own hub but make no guarantees it will run smoothly.
Feel free to request features and I may or may not get to them. You're always welcome to create a pull request.

## Available Apps

### Schedule Manager

- Timetable-based scheduling for switches, dimmers, window shades, buttons, locks, garage doors, and custom device commands (any device).
- Dimmer schedules can set a color temperature or color and slowly fade to their level.
- Supports static, sunrise/sunset, and Hub Variable times; copied or synchronized schedules across compatible devices.
- Configuration, installation, and usage details are documented in [`apps/schedule-manager/README.md`](apps/schedule-manager/README.md).

### Automatic Timer

- Turns a switch on or off automatically after a configurable amount of time.
- An optional override switch stops the timer from running, and the app can manage the override switch's state too.
- Configuration, installation, and usage details are documented in [`apps/automatic-timer/README.md`](apps/automatic-timer/README.md).

### Laundry Notifications
- Parent/child app that monitors a laundry machine's vibration sensor.
- Reads a hub variable (String) that stores the name of the person to notify.
- Sends configurable notifications to the device mapped to that name and resets the hub variable back to the string value `null` 30 minutes after the cycle completes (unless a new cycle restarts first). Optionally toggles a switch while the cycle is running.
- Configuration, installation, and usage details are documented in [`apps/laundry-notifications/README.md`](apps/laundry-notifications/README.md).
