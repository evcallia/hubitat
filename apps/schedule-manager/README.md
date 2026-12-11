# Schedule Manager

[![lifetime downloads since v3.9.0](https://img.shields.io/github/downloads/evcallia/hubitat/schedule-manager-child.groovy?displayAssetName=false&label=lifetime%20downloads%20since%20v3.9.0)](https://github.com/evcallia/hubitat/releases)

## Overview
This app provides a timetable for scheduling device states, levels, positions, and actions. Each device can have any number of schedules, and schedules can be copied or kept synchronized across compatible devices.

See below for features and advanced options.

## Features
- Schedule any number of switches, dimmers, window shades, buttons, locks, and garage doors
- Schedules based on selected time or sunrise/set with offset
- Schedules based on Hub Variable time (date, time or datetime)
- Individual schedules may be paused
- Set the desired state, level, shade position, or action at each scheduled time
- Set a color temperature or color for color bulbs, and slowly fade dimmers to their level
- Copy a schedule to other configured devices of the same selected type
- Link copied schedules so future edits remain synchronized across devices
- Run any device command (with parameters) on a schedule using the **Custom** type, e.g. a vacuum scene or an alarm's `setMode`

## Advanced Options
1. [Optional] Configure modes for which the schedule should apply
   - [Optional] Turn off devices when mode changes to an unselected mode
   - [Optional] Restore devices to latest schedule when mode changes to a selected mode
     - [Optional] Only restore when coming from an unselected mode (e.g. Away -> Evening restores, Evening -> Night doesn't)
2. [Optional] Configure switches which must be set for schedules to be applied
   - Select any number of switches; each gets an on/off toggle for its required state, e.g. "Override must be off"
     and "Morning Swim must be on". All of them must match.
3. [Optional] Only run schedules between two times, e.g. 5:00 AM to sunrise
   - Each end is a time, or sunrise/sunset with an offset in minutes
   - A window that ends before it starts runs overnight (e.g. 22:00 to 06:00); the same start and end means all day
   - Restores after a reboot or mode change only happen inside the window, and restore from the latest schedule that
     ran inside it
4. [Optional] Turn "on" devices before issuing "setLevel" command.
   - Useful when a device doesn't turn on via a setLevel command
5. [Optional] Pause all schedules
6. [Optional] Restore device settings to latest schedule when hub reboots
   - When enabled, may be configured on a per-schedule basis
7. [Optional] Enable dual times to run at the earlier or later value per schedule
8. [Optional] Configure dimmer or shade schedules not to run if the device is already above/below the scheduled level or position

## Usage
Add the code for both the parent and child apps. Install a new instance of the parent app and begin using it.

You may also install via Hubitat Package Manager. Search for "Schedule Manager" and follow installation instructions.

The child app requires OAuth in order to edit schedules. You can enable this by opening the Hubitat sidenav and clicking 
"Apps Code". Find "Schedule Manager (Child App)" and click it. This opens code editor. On the top right, click the 
three stacked dots to open the menu and select "OAuth" > "Enable OAuth in App". 

If you ever update your OAuth token, you must click 'Refresh OAuth Token' in the 'Advanced Options' of each child 
instance in order for the app to get the new token.

### Example
Here we'll walk through the setup of an app:
1. Assign a name
2. Select any number of devices to control (any device; see [Custom Commands](#custom-commands)).
    - They will automatically appear in a table below
    - You must have at least one schedule for a device (you cannot remove all of them)
3. Set up the table of schedules how you'd like it
   - You may click the "Type" of a device to change the capability you're controlling (if there are multiple capabilities)
   - Click the "+" under "Add Run" to add new schedules for a device
   - Configure a static time for a schedule
   - Or configure a device to run at a Hub Variable time or at sunrise/set (with offset)
   - Check which days the schedule should apply
   - Enable/pause a schedule
   - Configure the desired state, level, position, or action of a device
   - Copy or link schedules to other devices of the same type
   - You may remove a schedule by clicking the "X" next to a schedule

Click **Done** or **Update** after making changes so Hubitat stores the configuration and rebuilds the scheduled jobs.

### Copying and Linking Schedules

Use the copy icon in the **Copy / Link** column to choose one or more compatible target devices.

- Leave **Keep these in sync** unchecked to create independent copies. Later edits to the source do not affect them.
- Enable **Keep these in sync** to create a linked group. Editing the time, days, pause/restore settings, desired value, or action on any member updates the other members.
- A target already in the same linked group is skipped instead of receiving a duplicate schedule.
- Button schedules are only copied when the target supports the selected action and button number.
- Custom command schedules are only copied when the target supports the same command and parameter values.
- Dimmer schedules with a color temperature or color are only copied to lights that support it.

Linked schedules display a matching letter badge, such as **A** or **B**, beside the unlink icon. Select the badge to see every device and effective run time in that group. Select the unlink icon to detach that schedule while leaving its configuration in place. If only one member remains, it is automatically changed back to an independent schedule.

### Dimmers: Color and Fading

Click a dimmer schedule's level (in the **Brightness / Open %** column) to open its light settings:

- **Level**: 0-100. A level of 0 turns the light off.
- **Color** (shown when the device supports it):
  - *Don't change* leaves the light's color as it is.
  - *Color temperature* sets the white color in kelvin, e.g. 2700 (warm) to 6500 (daylight). Needs the
    `ColorTemperature` capability.
  - *Color* sets a color from a color picker. Needs the `ColorControl` capability. The picker sets the hue and
    saturation; the level sets the brightness.
- **Fade slowly to this level**: the light goes from the **start level** to the schedule's level over the time you
  choose (10 seconds to 24 hours).
  - Leave the start level blank to start from the light's current level (0 if it is off). Set a start level of 0 to
    fade up from off, or a level of 0 to fade out and turn off.
  - Schedule Manager sets the level in steps, about one level per step, every 3 to 60 seconds, so it works with any
    dimmer. The color is set with the first step.
  - The fade stops if the light is turned off, its level is changed (from a switch, dashboard or another app),
    another schedule for the light runs, or the mode changes to an unselected mode with "Turn off all devices in
    unselected modes" on. Level reports from the fade's own steps don't stop it.
  - **If the light is already on or off**: *Skip the fade if the light is already on* (e.g. a wake-up fade when
    you're already up) or *already off* (e.g. a fade out when the light was already turned off). A skipped fade
    leaves the light as it is. It continues after clicking **Done** or
    **Update** and after the daily refresh.
  - Restoring after a hub reboot or mode change goes straight to the schedule's level and color without fading.
  - "Don't run if value is greater/less" compares the light's current level with the schedule's (final) level.

The table shows the color temperature (e.g. `2700K`), a color swatch, and the fade (e.g. `fade from 5 30 min`) under
the level.

### Custom Commands

Any device can run one of its own commands on a schedule, similar to Rule Machine's "Run Custom Action". Typical uses are starting a robot vacuum or a vacuum scene, or setting an alarm system to Home/Away.

1. Select the device under **Select Devices**, which accepts any device. Devices without a supported type (switch, dimmer, shade, button, lock, or garage door) start with the **Custom** type. Any other device can be switched to **Custom** by clicking its type.
2. Click **Select Command** in the **Desired State/Action** column.
3. Pick a command. Its parameters appear below it:
   - Enum parameters are shown as a dropdown of the driver's allowed values (for example `Disarmed`, `Home`, `Away`).
   - Number parameters accept numbers and respect any range the driver declares.
   - Text parameters are sent exactly as typed, including spaces.
   - Parameters marked `*` are required. Optional parameters may be left blank; blank ones at the end are left out of the
     command, the way Hubitat's own apps call it. If a driver logs an error when an optional parameter is left blank,
     fill that parameter in.
4. Submit. The table shows the command that will run, for example `setMode("Home")` or `vacuumScene("10052069 ")`.

The command and parameters are checked when saved, copied, and run. If the device no longer supports the command or a value is no longer valid, the run is skipped and an error is logged.

Restoring after a hub reboot or mode change is **off by default** for custom command schedules, since re-running commands such as "start cleaning" is rarely wanted. Enable it per schedule in the **Restore** column when it makes sense, such as for an alarm mode. Custom command devices are not changed when "Turn off all devices in unselected modes" runs.

Custom command schedules are only copied to devices that support the same command and parameters. A linked schedule's
command can only be changed to one that every linked device supports.

Changing a device's selected type unlinks that device's linked schedules because schedule fields are not necessarily compatible across types. Schedule Manager displays a confirmation before making this change. Other members remain linked when at least two are left.

![example-setup.png](./example-setup.png)

## Anatomy
This app consists of a parent, used essentially for grouping, and a child app which performs all the logic.

You may add as many child apps with as many devices as you'd like. I find it helpful to group child apps by similar
schedules rather than just throw everything into a single instance.
