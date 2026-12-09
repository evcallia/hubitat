/**
 * ==========================  Schedule Manager (Child App) ==========================
 *
 *  DESCRIPTION:
 *  This app allows users to configure a time table, per device, and schedule the desired state for each configured time. 
 *  Users can select any number of switches/dimmers/shades/buttons, schedule them based on a set time, hub variable or sunrise/set (with offset), 
 *  and configure the desired state/action for that time. Additionally, users can pause the schedule for individual times. 
 *  Advanced options include only running for desired modes or when a specific switch is set in addition to the ability 
 *  to manually pause all schedules.
 *
 *  For feature details and installation instructions, see README at 
 *  https://github.com/evcallia/hubitat/tree/main/apps/schedule-manager
 *
 *  Community Forum: https://community.hubitat.com/t/release-schedule-manager-app/145646
 *
 *  Copyright 2024 Evan Callia
 *  Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License. You may obtain a copy of the License at:
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software distributed under the License is distributed
 *  on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License
 *  for the specific language governing permissions and limitations under the License.
 *
 * =======================================================================================
 *
 *  NOTICE: This file has been modified by *Evan Callia* under compliance with
 *  the Apache 2.0 License from the original work of *Switch Scheduler and More*.
 *
 * Below link is for original source (@kampto)
 * https://github.com/kampto/Hubitat/blob/main/Apps/Switch%20Scheduler%20and%20More
 *
 * =======================================================================================
 *
 *  Changelog:
 *
 *  1.0.0 - 2024-11-18 - Initial release
 *  1.0.1 - 2024-11-25 - Fix typo when logging
 *                     - Fix sunrise/set offset not accounted for
 *                     - Fix issue where sunrise/set wasn't updated daily
 *  1.1.0 - 2024-12-31 - BREAKING CHANGE - App name will be reset
 *                     - Show "(paused)" in app name when app is paused
 *                     - Additional error handling for default schedules and when new devices are added to a schedule
 *  2.0.0 - 2025-04-01 - BREAKING CHANGE - Sunrise/set times will not update unless app is re-saved. It will still run, just using the sunrise/set values at the time the app was updated.
 *                     - Additional error handling for default schedules and when new devices are added to a schedule
 *                     - Support for Hub Variables (datetime) used as start time
 *                       - This allows users to select a Hub Variable to be used as the start time for schedules
 *                       - Can use datetime, time or date (at midnight)
 *                       - Supports variable renaming
 *                       - Registers the use of a Hub Variable with the Hub
 *                       - Update schedules when the Hub Variable changes
 *                     - Fix null pointer that happened occasionally when a new device was added
 *  2.0.1 - 2025-04-03 - Fix app version not showing properly
 *  2.0.2 - 2025-04-21 - Fix error when offset is applied to "time" or "date" only Hub Variables
 *  3.0.0 - 2025-08-12 - BREAKING CHANGE - OAuth required to edit schedules
 *                     - Schedules will continue to run even if oauth is not enabled
 *                     - Modernize UI - Better looking table, popup system for inputs
 *                     - Add ability to manually refresh OAuth token
 *                     - Add support for button devices - push, doubleTap, hold, release
 *                     - Refresh schedules when hub restarts
 *  3.1.0 - 2025-08-13 - Advanced option to restore device state to most recent schedule after hub reboot
 *                     - Advanced option to manually restore device state to most recent schedule
 *  3.2.0 - 2025-08-18 - Add option to set hub restore functionality (when enabled) to be configured on a per-schedule basis
 *                       - New column in table will appear exposing this setting
 *                       - Note that the manual restore also respects these settings, even if the column is hidden
 *  3.2.1 - 2025-09-23 - Automatically stagger the daily sunrise/sunset refresh away from user schedules in the 1 AM hour
 *                     - Allow for configuring debug log duration
 *  3.3.0 - 2025-10-08 - Add advanced option to configure dual times and run at the earlier or later value
 *                     - Update cron generation and UI to support dual-time schedules
 *  3.4.0 - 2025-11-04 - Add advanced option to configure schedules not to run if device is already above/below scheduled level
 *                     - Bug fix for c-5 hub: prevent page refresh when popup is opened
 *  3.5.0 - 2025-11-17 - Add advanced option to turn off devices when mode changes to an unselected mode
 *                     - Add advanced option to restore devices to latest schedule when mode changes to a selected mode
 *  3.6.0 - 2025-02-04 - Add support for restoring button devices after hub reboot and mode changes
 *                     - Add support for lock devices (lock/unlock actions)
 *                     - Add support for garage door/gate devices (open/close actions)
 *                     - Advanced option for locks to auto-lock and doors to auto-close when mode changes to unselected mode
 *                     - Bug fix for curent level is greater/less than desired level - Runs were skipped if switch was off
 *  3.6.1 - 2026-06-09 - Sort hub variable options alphabetically
 *                     - Bug fix for restoring state when "current level is greater/less than desired level" is set
 *                     - Add safeguard for when "only run schedules during selected mode" is set but no modes are selected
 *  3.7.0 - 2026-09-17 - Community modification: Add native WindowShade support
 *                     - Support for WindowShade devices
 *                     - Support shade position comparisons and restore-after-boot/mode-change
 *                     - Close shades when mode-restriction shutdown is enabled
 *                     - Copy schedules or link them across compatible devices for synchronized editing
 *                     - Show linked-group membership
 *                     - Fix null pointer 'only run when switch is set' is set with no switch selected
 *  3.8.0 - 2026-12-08 - Add "Custom" device type to run any device command on a schedule (like Rule Machine's custom command action)
 *                       - Device selection now accepts any device; devices without a supported type start as "Custom"
 *                       - Choose the command and its parameters per schedule; enum parameters show their allowed values
 *                       - Commands and parameters are validated when saved, copied, and run
 *                       - Restore after reboot/mode change defaults to off for custom command schedules
 *                     - Fix copy schedule error response being empty when the source schedule is not found
 *                     - Button, lock and garage door schedules: choose the action (and button number) in a popup instead of dropdowns in the table
 *                     - Device type change confirmation and copy "skipped targets" messages use the app's popup instead of browser dialogs
 *                     - Support Hubitat's dark mode in the schedule table, popups and settings text
 *                     - Option to restore after a mode change only when coming from an unselected mode (e.g. Away -> Evening, not Evening -> Night)
 */

import groovy.json.JsonOutput
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Calendar
import org.quartz.CronExpression

def titleVersion() {
    state.name = "Schedule Manager"
    state.version = "3.8.0"
}

definition(
    name: "Schedule Manager (Child App)",
    label: "Schedule Manager Instance",
    namespace: "evcallia",
    author: "Evan Callia",
    description: "Child app for schedule manager",
    category: "Control",
    parent: "evcallia:Schedule Manager",
    iconUrl: "",
    iconX2Url: "",
    oauth: true
)
preferences { page(name: "mainPage") }


//****  Main Page Inputs/Set-Up ****//

def mainPage() {
    if (app.getInstallationState() != "COMPLETE") {
        hide = false
    } else {
        hide = true
    }

    if (state.devices == null) state.devices = [:]

    if (logEnableBool) { logDebug "Main Page Refresh. Devices: ${devices}" }

    dynamicPage(name: "mainPage", title: "", install: true, uninstall: true) {
        displayTitle()

        section(getFormat("header", "Initial Set-Up"), hideable: true, hidden: hide) {
            input name: "appName", type: "string", title: "<b>Name this App</b>", required: true, submitOnChange: true, width: 3
            input "devices", "capability.*", title: "<b>Select Devices</b><br><small>Any device can be selected. Switches, dimmers, shades, buttons, locks, and garage doors get their usual controls; other devices (such as a vacuum or alarm system) can run any of their commands.</small>", required: true, multiple: true, submitOnChange: true, width: 6

            getSelectedDevices().each { dev ->
                if (!state.devices["$dev.id"]) {
                    String initialCapability = getInitialCapability(dev)
                    state.devices["$dev.id"] = [
                        zone: 0,
                        capability: initialCapability,
                        schedules: [
                            (UUID.randomUUID().toString()): newScheduleFor(initialCapability)
                        ],
                    ]
                }
            }

            if (appName) {
                String label = appName
                if (pauseBool) {
                    label += " <span style='color:red'>(Paused)</span>"
                }
                app.updateLabel(label)
                updated()
            }
        }

        // Needs to happen before table is rendered so 'Restore' column is conditionally rendered properly
        if (!modeBool) {
            if (turnOffUnselectedModesBool) {
                modeSettingsCleared = true
                app?.updateSetting("turnOffUnselectedModesBool", [value: "false", type: "bool"])
            }
            if (restoreAfterModeChangeBool) {
                modeSettingsCleared = true
                app?.updateSetting("restoreAfterModeChangeBool", [value: "false", type: "bool"])
            }
        }

        section {
            List selectedDevices = getSelectedDevices()
            if (selectedDevices) {
                def devicesToRemove = []
                state.devices.each { deviceId, deviceConfig ->
                    // If the device ID is not in the currently selected devices, mark it for removal
                    if (!selectedDevices.find { it.id == deviceId }) {
                        devicesToRemove << deviceId
                    }
                }

                // Remove the devices from state.devices
                devicesToRemove.each { deviceId ->
                    state.devices.remove(deviceId)
                }
                if (devicesToRemove) clearOrphanedLinkGroups()

                paragraph displayTable()
            }
        }


//***  Advanced Inputs ***//

        section(getFormat("header", "Advanced Options"), hideable: true, hidden: false) {
            input "updateButton", "button", title: "Update/Store schedules without hitting Done"
            input "refreshOAuthToken", "button", title: "Refresh OAuth Token"
            input "restoreStateButton", "button", title: "Restore state of all devices to most recent schedule"
            input name: "modeBool", type: "bool", title: getFormat("important2", "<b>Only run schedules during a selected mode?</b><br><small>Home, Away,.. Applies to all Devices</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:10px'
            if (modeBool) {
                input name: "mode", type: "mode", title: getFormat("important2", "<b>Select mode(s) for schedules to run</b>"), defaultValue: false, submitOnChange: true, style: 'margin-left:70px', multiple: true
                input name: "turnOffUnselectedModesBool", type: "bool", title: getFormat("important2", "<b>Turn off all devices in unselected modes?</b><br><small>When the mode changes to an unselected option, all controllable devices will be turned off.</small><br><small>Additionally, locks will be locked, doors will be closed, and shades will be closed.</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:70px'
                input name: "restoreAfterModeChangeBool", type: "bool", title: getFormat("important2", "<b>Restore to latest schedule after mode change?</b><br><small>When the mode changes to a selected option, devices will be restored using the latest schedule.<br>Adds \"Restore\" column.</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:70px'
                if (restoreAfterModeChangeBool) {
                    input name: "restoreOnlyFromUnselectedModeBool", type: "bool", title: getFormat("important2", "<b>Only restore when coming from an unselected mode?</b><br><small>For example Away -> Evening restores, but Evening -> Night (both selected) leaves devices as they are.</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:130px'
                }
            }
            input name: "switchActivationBool", type: "bool", title: getFormat("important2", "<b>Only run schedules when a specific switch is set</b>"), defaultValue: false, submitOnChange: true, style: 'margin-left:10px'
            if (switchActivationBool) {
                input name: "activationSwitch", type: "capability.switch", title: getFormat("important2", "Select required switch for activation"), submitOnChange: true, style: 'margin-left:70px', multiple: false, required: true
                input name: "activationSwitchOnOff", type: "enum", title: getFormat("important2", "on or off?"), submitOnChange: true, style: 'margin-left:70px', multiple: false, required: true, options: ["on", "off"]
            }
            input name: "activateOnBeforeLevelBool", type: "bool", title: getFormat("important2", "<b>Set 'on' before 'level'?</b><br><small>Use this option if a device does not turn on with a 'setLevel' command, but first needs to be turned on</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:10px'
            input name: "onlyRunWhenNotAlreadySetBool", type: "bool", title: getFormat("important2", "<b>Only run when not already set?</b><br><small>When enabled, dimmer/shade schedules can skip running based on the current level/position versus the desired value.<br>Adds 'Don't Run If Value Is' column.</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:10px'
            input name: "dualTimeBool", type: "bool", title: getFormat("important2", "<b>Enable earlier/later dual times?</b><br><small>Allows each schedule to configure two times and run at the earlier or later value.<br>Adds 'Earlier or Later' column.</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:10px'
            input name: "restoreAfterBootBool", type: "bool", title: getFormat("important2", "<b>Restore device states after hub reboot?</b><br><small>When enabled, devices will be set to their last scheduled state after hub restart.<br>Adds \"Restore\" column.<br>The most recent run for a schedule must be within 7 days or it will be ignored.<br>If 'modes' or 'activation switch' are selected, restore will only take place if those conditions are met.</small>"), defaultValue: false, submitOnChange: true, style: 'margin-left:10px'
            input name: "pauseBool", type: "bool", title: getFormat("important2","<b>Pause all schedules</b>"), defaultValue:false, submitOnChange:true, style: 'margin-left:10px'
            input name: "logEnableBool", type: "bool", title: getFormat("important2", "<b>Enable Logging of App based device activity and refreshes?</b><br><small>Auto disables after configured duration</small>"), defaultValue: true, submitOnChange: true, style: 'margin-left:10px'
            if (logEnableBool) {
                input name: "logEnableMinutes", type: "number", title: getFormat("important2", "<b>How many minutes should logging stay enabled?</b><br><small>0 = Indefinite</small>"), defaultValue: 60, submitOnChange: true, style: 'margin-left:70px'
            }
        }


//****  Notes Section ****//

        section(getFormat("header", "Usage Notes"), hideable: true, hidden: hide) {
            paragraph """
                <ul>
                    <li>Use for any switch, outlet, dimmer, shade, button, lock, or garage door/gate. WindowShade devices are supported directly. Add as many as you want to the table.</li>
                    <li>Any device can run one of its own commands (such as a vacuum scene or an alarm's setMode) using the 'Custom' type. Devices without a supported type start as Custom; others can be switched by clicking their Type. Click 'Select Command' to pick the command and its parameters. Restore after reboot/mode change is off by default for these schedules.</li>
                    <li>In order to use this app, you must enable OAuth. This can be done by opening the Hubitat sidenav and clicking 'Apps Code'. Find 'Schedule Manager (Child App)' and click it. This opens code editor. On the top right, click the three stacked dots to open the menu and select 'OAuth' > 'Enable OAuth in App'.</li>
                    <li>If you ever update your OAuth token, you must click 'Refresh OAuth Token' in the 'Advanced Options' of this instance in order for the app to get the new token.</li>
                    <li>Enter Start time in 24 hour format.</li>
                    <li>To use Sunset/Sunrise with/- offset, check 'Use Sun Set/Rise' box, check sunrise or sunset icon, click number to enter offset.</li>
                    <li>To use Hub Variables with/- offset, check 'Use Hub Variable' box, select your variable, click number to enter offset.</li>
                    <li>If you make/change a schedule, it wont take unless you hit 'Done' or 'Update/Store'.</li>
                    <li>Optional: Select which modes to run schedules for.</li>
                    <ul>
                        <li>Optional: Turn off devices when mode changes to an unselected mode. Locks will auto-lock, garage doors/gates will auto-close, and shades will close.</li>
                        <li>Optional: Restore devices to latest schedule when mode changes to a selected mode. When this option is selected, a new column called "Restore" will appear in the table where you can manage this setting for individual times.</li>
                        <li>Optional: Only restore when coming from an unselected mode. For example, with Evening and Night selected, Away -> Evening restores but Evening -> Night leaves devices as they are.</li>
                    </ul>
                    <li>Optional: Select a switch that needs to be set on/off in order for schedules to run. This can be used as an override switch or essentially a pause button for all schedules.</li>
                    <li>Optional: Select whether you want device to first receive an 'on' command before a 'setLevel' command. Useful if a device does not turn on via a 'setLevel' command.</li>
                    <li>Optional: Select whether you want to restore device state to last known schedule after hub reboot. When this option is selected, a new column called "Restore" will appear in the table where you can manage this setting for individual times. This respects the options for 'modes' and 'activation switches'. If there is not a schedule for the device in the last 7 days then the restore will be ignored. This is common if you're using hub variables and the value changed to some time in the future.</li>
                    <li>Optional: Enable dual times. This allows you to select 2 times for a schedule and have it run at the earlier/later of them. Adds 'Earlier or Later' column.</li>
                    <li>Optional: Configure dimmer/shade schedules not to run if the device is already above/below the scheduled level/position. Adds 'Don't Run If Value Is' column.</li>
                    <li>Optional: Select whether you want to pause all schedules.</li>
                </ul>"""
        }

        section(getFormat("header", "Support")) {
            paragraph """
                <ul>
                    <li>Donations are welcome and appreciated! Support the project using <a href='https://www.paypal.com/donate/?hosted_button_id=P38WNJK735N9N'>PayPal</a> or <a href='https://venmo.com/u/Evan-Callia'>Venmo</a>.</li>
                    <li><b>Need help?</b> Visit the <a href='https://community.hubitat.com/t/release-schedule-manager-app/145646' target='_blank'>Hubitat Community</a> for support.</li>
                    <li><b>Found a bug?</b> Please post it on the community thread or report it on the <a href='https://github.com/evcallia/hubitat/tree/main/apps/schedule-manager'>GitHub Repository</a> by opening an issue.</li>
                </ul>"""
        }
    }
}

//****  API Routes ****//
mappings {
    path("/updateTime") {
        action: [POST: "updateTime"]
    }

    path("/updateOffset") {
        action: [POST: "updateOffset"]
    }

    path("/updateDesiredLevel") {
        action: [POST: "updateDesiredLevel"]
    }

    path("/updateHubVariable") {
        action: [POST: "updateHubVariable"]
    }

    path("/getHubVariableOptions") {
        action: [GET: "getHubVariableOptions"]
    }

    path("/updateButtonConfig") {
        action: [POST: "updateButtonConfig"]
    }

    path("/updateLockAction") {
        action: [POST: "updateLockAction"]
    }

    path("/updateDoorAction") {
        action: [POST: "updateDoorAction"]
    }

    path("/getCustomCommands") {
        action: [GET: "getCustomCommands"]
    }

    path("/updateCustomCommand") {
        action: [POST: "updateCustomCommand"]
    }

    path("/getScheduleTable") {
        action: [GET: "getScheduleTable"]
    }

    path("/getLinkedScheduleGroup") {
        action: [GET: "getLinkedScheduleGroup"]
    }

    path("/getCopyTargetDevices") {
        action: [GET: "getCopyTargetDevices"]
    }

    path("/copyScheduleToDevices") {
        action: [POST: "copyScheduleToDevices"]
    }
}

//****  API Route Handlers ****//
def updateTime() {
    logDebug "updateTime called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def timeType = json.timeType
    def newStartTime = json.startTime
    def zdt = ZonedDateTime.now().withHour(newStartTime.split(':')[0].toInteger())
                                .withMinute(newStartTime.split(':')[1].toInteger())
                                .withSecond(0)
                                .withNano(0)
    def formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ")
    def schedule = state.devices[deviceId].schedules[scheduleId]
    if (timeType == "secondary") {
        def secondary = ensureSecondaryTimeConfig(schedule)
        secondary.startTime = zdt.format(formatter)
    } else {
        schedule.startTime = zdt.format(formatter)
    }
    syncLinkedSchedules(deviceId, scheduleId)
}

def updateOffset() {
    logDebug "updateOffset called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def timeType = json.timeType
    def newOffset = json.offset.toInteger()
    def schedule = state.devices[deviceId].schedules[scheduleId]

    if (timeType == "secondary") {
        def secondary = ensureSecondaryTimeConfig(schedule)
        secondary.offset = newOffset
    } else {
        schedule.offset = newOffset
    }

    refreshVariables()
    syncLinkedSchedules(deviceId, scheduleId)

    if (timeType == "secondary") {
        def secondary = ensureSecondaryTimeConfig(schedule)
        if (secondary.useVariableTime) {
            render contentType: "application/json", data: JsonOutput.toJson([startTime: formatHubVariableNameWithTime(secondary.variableTime, secondary.startTime), offset: newOffset, varType: "hubVariable", timeType: "secondary"])
        } else {
            def newStartTime = getTimeFromDateTimeString(secondary.startTime)
            render contentType: "application/json", data: JsonOutput.toJson([startTime: newStartTime, offset: newOffset, varType: "sun", timeType: "secondary"])
        }
    } else {
        if (schedule.useVariableTime) {
            render contentType: "application/json", data: JsonOutput.toJson([startTime: formatHubVariableNameWithTime(schedule.variableTime, schedule.startTime), offset: newOffset, varType: "hubVariable", timeType: "primary"])
        } else {
            def newStartTime = getTimeFromDateTimeString(schedule.startTime)
            render contentType: "application/json", data: JsonOutput.toJson([startTime: newStartTime, offset: newOffset, varType: "sun", timeType: "primary"])
        }
    }
}

def updateDesiredLevel() {
    logDebug "updateDesiredLevel called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def newLevel = json.level.toInteger()
    state.devices[deviceId].schedules[scheduleId].desiredLevel = newLevel
    syncLinkedSchedules(deviceId, scheduleId)
}

def updateHubVariable() {
    logDebug "updateHubVariable called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def timeType = json.timeType
    def newVariable = json.hubVariable
    def schedule = state.devices[deviceId].schedules[scheduleId]

    if (timeType == "secondary") {
        def secondary = ensureSecondaryTimeConfig(schedule)
        secondary.variableTime = newVariable
    } else {
        schedule.variableTime = newVariable
    }

    updateVariableTimes()
    syncLinkedSchedules(deviceId, scheduleId)

    if (timeType == "secondary") {
        def secondary = ensureSecondaryTimeConfig(schedule)
        render contentType: "application/json", data: JsonOutput.toJson([startTime: formatHubVariableNameWithTime(newVariable, secondary.startTime), timeType: "secondary"])
    } else {
        render contentType: "application/json", data: JsonOutput.toJson([startTime: formatHubVariableNameWithTime(newVariable, schedule.startTime), timeType: "primary"])
    }
}

def getHubVariableOptions() {
    logDebug "getHubVariableOptions called"
    render contentType: "application/json", data: JsonOutput.toJson(getHubVariableList())
}

def updateButtonConfig() {
    logDebug "updateButtonConfig called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def buttonNumber = json.buttonNumber?.toInteger()
    def buttonAction = json.buttonAction
    if (buttonNumber != null) {
        state.devices[deviceId].schedules[scheduleId].buttonNumber = buttonNumber
    }
    if (buttonAction && ["doubleTap", "hold", "push", "release"].contains(buttonAction)) {
        state.devices[deviceId].schedules[scheduleId].buttonAction = buttonAction
    }
    syncLinkedSchedules(deviceId, scheduleId)
    render contentType: "application/json", data: JsonOutput.toJson([success: true])
}

def updateLockAction() {
    logDebug "updateLockAction called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def lockAction = json.lockAction
    if (lockAction && ["lock", "unlock"].contains(lockAction)) {
        state.devices[deviceId].schedules[scheduleId].lockAction = lockAction
    }
    syncLinkedSchedules(deviceId, scheduleId)
    render contentType: "application/json", data: JsonOutput.toJson([success: true])
}

def updateDoorAction() {
    logDebug "updateDoorAction called with args ${request.JSON}"
    def json = request.JSON
    def deviceId = json.deviceId
    def scheduleId = json.scheduleId
    def doorAction = json.doorAction
    if (doorAction && ["open", "close"].contains(doorAction)) {
        state.devices[deviceId].schedules[scheduleId].doorAction = doorAction
    }
    syncLinkedSchedules(deviceId, scheduleId)
    render contentType: "application/json", data: JsonOutput.toJson([success: true])
}

// Returns the selected device's commands (with normalized parameter metadata) and the
// schedule's current command so the custom command popup can render its inputs.
def getCustomCommands() {
    String deviceId = params.deviceId?.toString()
    String scheduleId = params.scheduleId?.toString()
    def dev = findSelectedDevice(deviceId)
    def schedule = state.devices[deviceId]?.schedules?.get(scheduleId)
    if (!dev || !schedule) {
        return render(contentType: "application/json", data: JsonOutput.toJson([success: false, error: "Device or schedule not found"]))
    }

    render contentType: "application/json", data: JsonOutput.toJson([
            success : true,
            device  : dev.toString(),
            commands: getCustomCommandDefinitions(dev),
            current : [command: schedule.customCommand, args: schedule.customArgs ?: []]
    ])
}

def updateCustomCommand() {
    logDebug "updateCustomCommand called with args ${request.JSON}"
    def json = request.JSON
    String deviceId = json.deviceId?.toString()
    String scheduleId = json.scheduleId?.toString()
    String command = json.command?.toString()
    List args = (json.args instanceof List) ? json.args.collect { it == null ? "" : it.toString() } : []

    def dev = findSelectedDevice(deviceId)
    def schedule = state.devices[deviceId]?.schedules?.get(scheduleId)
    if (!dev || !schedule) {
        return render(contentType: "application/json", data: JsonOutput.toJson([success: false, error: "Device or schedule not found"]))
    }

    Map result = prepareCustomCommand(dev, command, args)
    if (result.error) {
        return render(contentType: "application/json", data: JsonOutput.toJson([success: false, error: result.error]))
    }

    // Linked schedules get the same command, so every linked device must support it too
    String linkGroup = schedule.linkGroup?.toString()
    if (linkGroup) {
        List<String> linkedErrors = []
        state.devices.each { memberDeviceId, memberConfig ->
            if (memberDeviceId.toString() == deviceId) return
            boolean linked = memberConfig.schedules?.any { memberScheduleId, memberSchedule -> memberSchedule?.linkGroup?.toString() == linkGroup }
            if (!linked) return
            def memberDevice = findSelectedDevice(memberDeviceId.toString())
            String memberError = memberDevice ? prepareCustomCommand(memberDevice, command, args).error : "is no longer selected"
            if (memberError) linkedErrors << "${memberDevice ?: memberDeviceId}: ${memberError}".toString()
        }
        if (linkedErrors) {
            String error = "This schedule is linked, and a linked device can't run this command. " + linkedErrors.join("; ") +
                    ". Unlink the schedule or choose a command every linked device supports."
            return render(contentType: "application/json", data: JsonOutput.toJson([success: false, error: error]))
        }
    }

    schedule.customCommand = command
    schedule.customArgs = trimTrailingEmptyArgs(args)
    syncLinkedSchedules(deviceId, scheduleId)
    render contentType: "application/json", data: JsonOutput.toJson([success: true, display: formatCustomCommand(schedule, dev)])
}

def getScheduleTable() {
    render contentType: "text/html", data: renderScheduleTableMarkup()
}

// Returns the members of a linked schedule group for the read-only details popup.
// The UI's short A/B/C labels are intentionally page-local; linkGroup remains the
// only persisted identity for a group.
def getLinkedScheduleGroup() {
    String deviceId = params.deviceId?.toString()
    String scheduleId = params.scheduleId?.toString()
    def sourceSchedule = state.devices[deviceId]?.schedules?.get(scheduleId)
    String linkGroup = sourceSchedule?.linkGroup?.toString()
    List members = []

    if (linkGroup) {
        state.devices.each { memberDeviceId, memberConfig ->
            memberConfig.schedules?.each { memberScheduleId, memberSchedule ->
                if (memberSchedule?.linkGroup?.toString() == linkGroup) {
                    def memberDevice = findSelectedDevice(memberDeviceId)
                    members << [
                            device : memberDevice?.toString() ?: memberDeviceId.toString(),
                            time   : getLinkedScheduleTimeLabel(memberSchedule),
                            current: memberDeviceId?.toString() == deviceId && memberScheduleId?.toString() == scheduleId
                    ]
                }
            }
        }
    }

    members.sort { a, b ->
        int deviceComparison = a.device.toString().toLowerCase() <=> b.device.toString().toLowerCase()
        deviceComparison != 0 ? deviceComparison : a.time.toString() <=> b.time.toString()
    }

    render contentType: "application/json", data: JsonOutput.toJson([
            success: linkGroup != null,
            members: members
    ])
}

private String getLinkedScheduleTimeLabel(Map schedule) {
    try {
        def effectiveInfo = getEffectiveTimeConfig(schedule)
        Map config = effectiveInfo?.config ?: [:]
        String time = config.startTime ? formatTimeAmPm(getTimeFromDateTimeString(config.startTime.toString())) : "Select"
        String prefix = ""

        if (config.useVariableTime) {
            prefix = config.variableTime ? "${config.variableTime}: " : "Hub variable: "
        } else if (config.sunTime) {
            int offset = toIntOrNull(config.offset) ?: 0
            String offsetLabel = offset == 0 ? "" : " ${offset > 0 ? '+' : ''}${offset} min"
            prefix = "${config.sunset ? 'Sunset' : 'Sunrise'}${offsetLabel}: "
        }

        String timeNumber = (dualTimeBool && ["earlier", "later"].contains(schedule.earlierLater?.toString()?.toLowerCase())) ?
                (effectiveInfo?.isSecondary ? " (Time 2)" : " (Time 1)") : ""
        return "${prefix}${time}${timeNumber}"
    } catch (Exception e) {
        logError "Unable to format linked schedule time: ${e.message}"
        return "Time unavailable"
    }
}

// Returns other configured devices that share the source device's capability type,
// so a schedule's fields (desiredState/desiredLevel/buttonAction/etc.) stay meaningful
// when copied. Used to populate the "Copy Schedule" popup.
def getCopyTargetDevices() {
    logDebug "getCopyTargetDevices called with args ${params}"
    def sourceDeviceId = params.deviceId
    def sourceCapability = state.devices[sourceDeviceId]?.capability
    def result = [:]

    if (sourceCapability) {
        state.devices.each { targetId, targetConfig ->
            if (targetId != sourceDeviceId && targetConfig.capability == sourceCapability) {
                def targetDevice = findSelectedDevice(targetId)
                if (targetDevice) {
                    result[targetId] = targetDevice.toString()
                }
            }
        }
    }
    render contentType: "application/json", data: JsonOutput.toJson(result)
}

// Deep-clones a schedule's config (excluding the nested secondaryTime map's
// reference) so the copy is independent of the source going forward.
private LinkedHashMap<String, Object> cloneScheduleForCopy(Map source) {
    def copy = new LinkedHashMap(source)
    if (source.secondaryTime instanceof Map) {
        copy.secondaryTime = new LinkedHashMap(source.secondaryTime)
    }
    if (source.customArgs instanceof List) {
        copy.customArgs = new ArrayList(source.customArgs)
    }
    return copy
}

private List<String> getSupportedButtonActions(buttonDevice) {
    return buttonDevice?.getSupportedCommands()?.collect { it.toString() }?.intersect(["doubleTap", "hold", "push", "release"]) ?: []
}

// New schedules do not know their device's supported button commands when their
// defaults are created. Persist the first command shown by the UI so copying or
// executing the schedule uses the same action the user sees selected.
private void ensureButtonScheduleDefaults(Map schedule, buttonDevice) {
    if (!schedule) return

    if (schedule.buttonNumber == null) {
        schedule.buttonNumber = 1
    }
    if (!schedule.buttonAction || schedule.buttonAction == "No commands found") {
        List<String> supportedActions = getSupportedButtonActions(buttonDevice)
        if (supportedActions) {
            schedule.buttonAction = supportedActions[0]
        }
    }
}

// Button devices can expose different commands and numbers of buttons even though
// they share the same Hubitat capability. Return a useful reason instead of copying
// or executing a schedule that the target device cannot support.
private String getButtonScheduleValidationError(Map schedule, targetDevice) {
    String action = schedule?.buttonAction?.toString()
    Integer buttonNumber = toIntOrNull(schedule?.buttonNumber)

    if (!action || action == "No commands found") {
        return "no supported button action is selected"
    }
    if (!targetDevice?.hasCommand(action)) {
        return "does not support the '${action}' command"
    }
    if (buttonNumber == null || buttonNumber < 1) {
        return "does not have a valid button number"
    }

    Integer buttonCount = toIntOrNull(targetDevice.currentValue("numberOfButtons"))
    if (buttonCount != null && buttonNumber > buttonCount) {
        return "has ${buttonCount} button${buttonCount == 1 ? '' : 's'}, but the schedule uses button ${buttonNumber}"
    }

    return null
}

//**** Custom Command Helpers ****//

// All devices this instance schedules (a copy, so callers may sort it freely)
private List getSelectedDevices() {
    return devices ? new ArrayList(devices) : []
}

// The type a newly selected device starts with, by priority:
// Shade > Dimmer > Button > Lock > Door > Switch, else Custom (any device can run its commands).
private String getInitialCapability(dev) {
    List<String> caps = dev?.capabilities?.collect { it.name } ?: []
    if ("WindowShade" in caps) return "Shade"
    if ("SwitchLevel" in caps) return "Dimmer"
    if (caps.any { it in ["PushableButton", "HoldableButton", "DoubleTapableButton", "ReleasableButton"] }) return "Button"
    if ("Lock" in caps) return "Lock"
    if ("GarageDoorControl" in caps) return "Door"
    if ("Switch" in caps) return "Switch"
    return "Custom"
}

// When a device leaves the Custom type, puts back each schedule's restore choice from before it became Custom.
private void restoreSettingsAfterCustom(String deviceId) {
    if (state.devices[deviceId]?.capability != "Custom") return
    state.devices[deviceId].schedules?.each { scheduleId, sched ->
        if (sched.containsKey("restoreBeforeCustom")) {
            sched.restore = sched.restoreBeforeCustom
            sched.remove("restoreBeforeCustom")
        }
    }
}

// A default schedule for a device of the given type. Custom command schedules don't
// restore after reboot/mode change by default: re-running an arbitrary command
// (e.g. starting a vacuum) is rarely wanted.
private Map newScheduleFor(String capability) {
    def schedule = generateDefaultSchedule()
    if (capability == "Custom") {
        schedule.restore = false
    }
    return schedule
}

private findSelectedDevice(deviceId) {
    if (deviceId == null) return null
    String id = deviceId.toString()
    return getSelectedDevices().find { it.id?.toString() == id }
}

// Normalizes a device's commands into a sorted list of
// [name, params: [[name, label, type, required, description, options, min, max]]].
// Drivers can declare the same command twice (capability + custom definition);
// these are merged, keeping the first definition and combining enum choices.
private List<Map> getCustomCommandDefinitions(dev) {
    Map<String, Map> byName = [:]
    dev?.getSupportedCommands()?.each { cmd ->
        String name = cmd?.name?.toString()
        if (!name) return

        List<Map> params = []
        List rawParams = []
        try {
            rawParams = cmd.parameters ?: []
        } catch (Exception ignored) {
            rawParams = []
        }
        if (rawParams) {
            rawParams.eachWithIndex { p, idx -> params << normalizeCommandParameter(p instanceof Map ? p : [type: p?.toString()], idx) }
        } else {
            (cmd.arguments ?: []).eachWithIndex { t, idx -> params << normalizeCommandParameter([type: t?.toString()], idx) }
        }

        Map existing = byName[name]
        if (!existing) {
            byName[name] = [name: name, params: params]
        } else {
            params.eachWithIndex { p, idx ->
                Map current = idx < existing.params.size() ? existing.params[idx] : null
                if (current == null) {
                    existing.params << p
                } else if (current.type == "ENUM" && p.type == "ENUM") {
                    p.options.each { opt ->
                        if (!current.options.find { it.value == opt.value }) current.options << opt
                    }
                }
            }
        }
    }
    return byName.values().sort { it.name.toLowerCase() }
}

private Map normalizeCommandParameter(Map raw, int index) {
    String rawName = raw?.name?.toString()
    boolean required = raw?.required == true || (rawName?.endsWith("*") ?: false)
    String label = rawName
    while (label?.endsWith("*")) {
        label = label.substring(0, label.length() - 1)
    }
    label = label?.trim()
    String type = (raw?.type ?: "STRING").toString().toUpperCase()

    List<Map> options = []
    if (type == "ENUM") {
        def constraints = raw?.constraints
        if (constraints instanceof Map) {
            constraints.each { k, v -> options << [value: k.toString(), label: (v ?: k).toString()] }
        } else if (constraints instanceof Collection) {
            constraints.each { c ->
                if (c instanceof Map) {
                    c.each { k, v -> options << [value: k.toString(), label: (v ?: k).toString()] }
                } else if (c != null) {
                    options << [value: c.toString(), label: c.toString()]
                }
            }
        }
    }

    BigDecimal min = null
    BigDecimal max = null
    def range = raw?.range?.toString()
    if (range && range.contains("..")) {
        int separator = range.indexOf("..")
        List<String> parts = [range.substring(0, separator), range.substring(separator + 2)]
        if (parts.size() == 2) {
            try { min = parts[0].trim().toBigDecimal() } catch (Exception ignored) {}
            try { max = parts[1].trim().toBigDecimal() } catch (Exception ignored) {}
        }
    }

    return [
            name       : label ?: "Parameter ${index + 1}",
            type       : type,
            required   : required,
            description: raw?.description?.toString(),
            options    : options,
            min        : min,
            max        : max
    ]
}

private List trimTrailingEmptyArgs(List args) {
    List trimmed = new ArrayList(args ?: [])
    while (trimmed && (trimmed[-1] == null || trimmed[-1].toString() == "")) {
        trimmed.remove(trimmed.size() - 1)
    }
    return trimmed
}

// Validates a command and its raw (string) arguments against the device's current
// command definitions and converts each argument to the parameter's declared type.
// Returns [error: String] on failure, or [args: List] ready to pass to the device.
private Map prepareCustomCommand(dev, String command, List rawArgs) {
    if (!command) {
        return [error: "no command is selected"]
    }
    Map definition = getCustomCommandDefinitions(dev).find { it.name == command }
    if (!definition) {
        return [error: "does not support the '${command}' command"]
    }

    List args = trimTrailingEmptyArgs(rawArgs)
    List<Map> params = definition.params ?: []
    if (args.size() > params.size()) {
        return [error: "'${command}' accepts ${params.size()} parameter${params.size() == 1 ? '' : 's'}, but ${args.size()} were provided"]
    }

    List converted = []
    for (int i = 0; i < params.size(); i++) {
        Map param = params[i]
        String raw = i < args.size() ? args[i]?.toString() : null
        boolean empty = raw == null || raw == ""

        if (empty) {
            if (param.required) {
                return [error: "parameter '${param.name}' is required"]
            }
            if (i < args.size()) converted << null
            continue
        }

        switch (param.type) {
            case "NUMBER":
            case "DECIMAL":
                BigDecimal number
                try {
                    number = raw.trim().toBigDecimal()
                } catch (Exception ignored) {
                    return [error: "parameter '${param.name}' must be a number"]
                }
                if (param.min != null && number < param.min) return [error: "parameter '${param.name}' must be at least ${param.min}"]
                if (param.max != null && number > param.max) return [error: "parameter '${param.name}' must be at most ${param.max}"]
                if (param.type == "NUMBER" && number.stripTrailingZeros().scale() <= 0) {
                    // Prefer Integer (what most drivers expect); a ternary would promote both branches to Long
                    long whole = number.longValue()
                    if (whole >= -2147483648L && whole <= 2147483647L) {
                        converted << Integer.valueOf((int) whole)
                    } else {
                        converted << Long.valueOf(whole)
                    }
                } else {
                    converted << number
                }
                break
            case "ENUM":
                if (param.options && !param.options.find { it.value == raw }) {
                    return [error: "'${raw}' is not a valid choice for parameter '${param.name}' (choices: ${param.options.collect { it.value }.join(', ')})"]
                }
                converted << raw
                break
            case "JSON_OBJECT":
            case "COLOR_MAP":
                try {
                    converted << new groovy.json.JsonSlurper().parseText(raw)
                } catch (Exception ignored) {
                    return [error: "parameter '${param.name}' must be valid JSON"]
                }
                break
            default:
                // STRING/TEXT and unknown types are passed through exactly as entered
                converted << raw
                break
        }
    }

    return [args: converted]
}

// Calls a device command by name with an explicit argument count, avoiding
// spread/reflection constructs the Hubitat sandbox may not allow.
private void invokeDeviceCommand(dev, String command, List args) {
    switch (args.size()) {
        case 0: dev."$command"(); break
        case 1: dev."$command"(args[0]); break
        case 2: dev."$command"(args[0], args[1]); break
        case 3: dev."$command"(args[0], args[1], args[2]); break
        case 4: dev."$command"(args[0], args[1], args[2], args[3]); break
        case 5: dev."$command"(args[0], args[1], args[2], args[3], args[4]); break
        case 6: dev."$command"(args[0], args[1], args[2], args[3], args[4], args[5]); break
        default: throw new IllegalArgumentException("commands with more than 6 parameters are not supported")
    }
}

// Runs a schedule's custom command on a device. Returns null on success, or the
// reason it did not run (also logged).
private String runCustomCommand(dev, Map schedule, String context) {
    Map prepared = prepareCustomCommand(dev, schedule?.customCommand?.toString(), schedule?.customArgs ?: [])
    if (prepared.error) {
        logError "Cannot ${context} custom command for ${dev}: ${prepared.error}"
        return prepared.error
    }
    try {
        invokeDeviceCommand(dev, schedule.customCommand.toString(), prepared.args)
        logDebug "${dev} ${context}: ${formatCustomCommand(schedule, dev)}"
        return null
    } catch (Exception e) {
        logError "Custom command ${formatCustomCommand(schedule, dev)} failed for ${dev}: ${e.message}"
        return e.message ?: "command failed"
    }
}

// Human-readable form of a schedule's command, e.g. setMode("Home") or setVolume(50).
// When the device is given, its parameter types decide which values are quoted.
private String formatCustomCommand(Map schedule, dev = null) {
    String command = schedule?.customCommand?.toString()
    if (!command) return null
    List args = trimTrailingEmptyArgs(schedule.customArgs ?: [])
    List<Map> params = dev ? (getCustomCommandDefinitions(dev).find { it.name == command }?.params ?: []) : []
    List<String> formatted = []
    args.eachWithIndex { arg, idx ->
        String value = arg == null ? "" : arg.toString()
        String type = idx < params.size() ? params[idx].type : null
        boolean numeric = type ? (type in ["NUMBER", "DECIMAL"]) : (value ==~ /-?\d+(\.\d+)?/)
        if (value == "") {
            formatted << "null"
        } else if (numeric || type in ["JSON_OBJECT", "COLOR_MAP"]) {
            formatted << value
        } else {
            formatted << "\"${value}\""
        }
    }
    String argText = formatted.join(", ")
    return "${command}(${argText})"
}

private String escapeHtmlText(value) {
    if (value == null) return ""
    return value.toString()
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
}

// If this schedule is linked to others (shares a linkGroup), mirror every field
// from it onto its linked siblings on other devices, so multiple devices can be
// driven by what is effectively one shared, editable schedule. Devices keep their
// own schedule entry (needed since run/restore logic dispatches per-device), but
// their content is kept identical automatically. Called after every edit that could
// touch a linked schedule.
private void syncLinkedSchedules(String deviceId, String scheduleId) {
    def sourceSchedule = state.devices[deviceId]?.schedules?.get(scheduleId)
    def linkGroup = sourceSchedule?.linkGroup
    if (!sourceSchedule || !linkGroup) return

    state.devices.each { otherDeviceId, otherConfig ->
        if (otherDeviceId == deviceId) return
        otherConfig.schedules.each { otherScheduleId, otherSchedule ->
            if (otherSchedule?.linkGroup == linkGroup) {
                def mirrored = cloneScheduleForCopy(sourceSchedule)
                mirrored.linkGroup = linkGroup
                otherConfig.schedules[otherScheduleId] = mirrored
            }
        }
    }
}

// A linkGroup only represents a link while at least two schedules share it. Clear
// singleton groups after a member is removed so the final schedule no longer shows
// as linked and a future copy starts a fresh group.
private void clearOrphanedLinkGroups() {
    Map<String, Integer> memberCounts = [:]
    state.devices?.each { countDeviceId, countDeviceConfig ->
        countDeviceConfig.schedules?.each { countScheduleId, countSchedule ->
            if (countSchedule?.linkGroup) {
                String linkGroup = countSchedule.linkGroup.toString()
                memberCounts[linkGroup] = (memberCounts[linkGroup] ?: 0) + 1
            }
        }
    }

    Set<String> orphanedGroups = [] as Set
    memberCounts.each { linkGroup, memberCount ->
        if (memberCount < 2) orphanedGroups << linkGroup
    }
    if (!orphanedGroups) return

    int clearedCount = 0
    state.devices?.each { cleanupDeviceId, cleanupDeviceConfig ->
        cleanupDeviceConfig.schedules?.each { cleanupScheduleId, cleanupSchedule ->
            if (cleanupSchedule?.linkGroup && orphanedGroups.contains(cleanupSchedule.linkGroup.toString())) {
                cleanupSchedule.linkGroup = null
                clearedCount++
            }
        }
    }
    logDebug "Cleared ${clearedCount} orphaned linked schedule group member(s)"
}

// A linked group is only valid while all participating devices use the same
// selected capability. If this device's capability changes, detach its schedules
// before applying the new type so later edits cannot mirror incompatible fields.
private void unlinkDeviceSchedulesForCapabilityChange(String deviceId, String newCapability) {
    def deviceConfig = state.devices?.get(deviceId)
    if (!deviceConfig || deviceConfig.capability == newCapability) return

    int unlinkedCount = 0
    deviceConfig.schedules?.each { _, schedule ->
        if (schedule?.linkGroup) {
            schedule.linkGroup = null
            unlinkedCount++
        }
    }

    if (unlinkedCount > 0) {
        clearOrphanedLinkGroups()
        logDebug "Unlinked ${unlinkedCount} schedule(s) for device ${deviceId} before changing capability from ${deviceConfig.capability} to ${newCapability}"
    }
}

// Copies one schedule entry from a source device onto one or more target devices
// of the same capability type. If "link" is true, the source and every new copy are
// tagged with a shared linkGroup so that future edits to any one of them (via
// syncLinkedSchedules) are mirrored to all the others - effectively one schedule
// driving multiple devices. If "link" is false, copies are independent one-time
// snapshots, same as before.
def copyScheduleToDevices() {
    logDebug "copyScheduleToDevices called with args ${request.JSON}"
    def json = request.JSON
    def sourceDeviceId = json.deviceId
    def sourceScheduleId = json.scheduleId
    List targetDeviceIds = json.targetDeviceIds ?: []
    boolean link = json.link == true || json.link == "true"

    def sourceSchedule = state.devices[sourceDeviceId]?.schedules?.get(sourceScheduleId)
    def sourceCapability = state.devices[sourceDeviceId]?.capability

    if (!sourceSchedule) {
        // A mapping handler's return value is its response, so return the render result
        return render(contentType: "application/json", data: JsonOutput.toJson([success: false, error: "Source schedule not found"]))
    }

    if (sourceCapability == "Button") {
        def sourceDevice = findSelectedDevice(sourceDeviceId)
        ensureButtonScheduleDefaults(sourceSchedule, sourceDevice)
    }

    // Reuse the source's existing linkGroup if it's already linked, so joining more
    // devices doesn't fork off a second, disconnected group.
    String linkGroup = link ? (sourceSchedule.linkGroup ?: UUID.randomUUID().toString()) : null

    int copiedCount = 0
    List skippedTargets = []
    targetDeviceIds.each { targetId ->
        def targetConfig = state.devices[targetId]
        def targetDevice = findSelectedDevice(targetId)
        String targetName = targetDevice?.toString() ?: targetId.toString()

        // Only copy onto devices of the same capability, to keep fields meaningful
        // (e.g. don't push a Shade position onto a Lock, or a Dimmer level onto a Button)
        if (!targetConfig || targetConfig.capability != sourceCapability) {
            skippedTargets << [deviceId: targetId, device: targetName, reason: "device type no longer matches the source"]
            return
        }

        // Repeating a linked copy to a device already in this group would create a
        // second identical cron entry and send every scheduled command twice.
        boolean alreadyLinked = link && targetConfig.schedules?.values()?.any { schedule ->
            schedule?.linkGroup == linkGroup
        }
        if (alreadyLinked) {
            skippedTargets << [deviceId: targetId, device: targetName, reason: "already has this linked schedule"]
            return
        }

        if (sourceCapability == "Button") {
            String validationError = getButtonScheduleValidationError(sourceSchedule, targetDevice)
            if (validationError) {
                skippedTargets << [deviceId: targetId, device: targetName, reason: validationError]
                return
            }
        }

        // Custom commands are device-specific; only copy onto devices that support the
        // same command with the same (valid) parameters.
        if (sourceCapability == "Custom" && sourceSchedule.customCommand) {
            String validationError = prepareCustomCommand(targetDevice, sourceSchedule.customCommand.toString(), sourceSchedule.customArgs ?: []).error
            if (validationError) {
                skippedTargets << [deviceId: targetId, device: targetName, reason: validationError]
                return
            }
        }

        def cloned = cloneScheduleForCopy(sourceSchedule)
        cloned.linkGroup = linkGroup
        targetConfig.schedules[UUID.randomUUID().toString()] = cloned
        copiedCount++
    }

    // Do not make a previously independent source appear linked when every target
    // was rejected. An existing link remains intact even if no new device was added.
    if (link && copiedCount > 0) {
        sourceSchedule.linkGroup = linkGroup
    }

    render contentType: "application/json", data: JsonOutput.toJson([success: true, copied: copiedCount, linked: link && sourceSchedule.linkGroup != null, skipped: skippedTargets])
}

//****  Theme colors  ****//
// Light values by default; Hubitat's dark theme sets data-hubitat-theme="dark" on <html> and defines
// its own palette variables (--surface-card, --text-color, ...), which the dark values reuse.
String loadThemeCSS() {
    return """
        <style>
            :root {
                --sm-surface: #FFFFFF;
                --sm-header-bg: #F5F5F5;
                --sm-text: rgba(0, 0, 0, 0.87);
                --sm-text-strong: #212121;
                --sm-text-muted: #424242;
                --sm-label: #616161;
                --sm-help: #757575;
                --sm-error: #C62828;
                --sm-border: #E0E0E0;
                --sm-border-light: #EEEEEE;
                --sm-unchecked: black;
                --sm-level: MediumBlue;
                --sm-purple: purple;
                --sm-custom: #7E57C2;
                --sm-badge-text: #0D47A1;
                --sm-badge-active-text: #1B5E20;
                --sm-badge-secondary-text: #004D40;
                --sm-link-badge-bg: #E3F2FD;
                --sm-link-badge-hover: #BBDEFB;
                --sm-link-badge-border: #90CAF9;
                --sm-popup-bg: #FFFFFF;
                --sm-input-bg: #FFFFFF;
                --sm-btn-secondary-bg: #E0E0E0;
                --sm-btn-secondary-text: #424242;
            }
            :root[data-hubitat-theme="dark"] {
                --sm-surface: var(--surface-card, #1e1e1e);
                --sm-header-bg: var(--hubitat-light-gray-2, #262626);
                --sm-text: var(--text-color, rgba(255, 255, 255, 0.87));
                --sm-text-strong: var(--text-color, rgba(255, 255, 255, 0.87));
                --sm-text-muted: var(--hubitat-neutral-80, #c9c9ce);
                --sm-label: var(--text-color-secondary, rgba(255, 255, 255, 0.6));
                --sm-help: var(--text-color-secondary, rgba(255, 255, 255, 0.6));
                --sm-error: var(--hubitat-warning-red, #ffb4ab);
                --sm-border: var(--hubitat-table-border-color, #404040);
                --sm-border-light: var(--hubitat-table-border-color, #404040);
                --sm-unchecked: var(--text-color-secondary, rgba(255, 255, 255, 0.6));
                --sm-level: #90CAF9;
                --sm-purple: #CE93D8;
                --sm-custom: #B39DDB;
                --sm-badge-text: #90CAF9;
                --sm-badge-active-text: #A5D6A7;
                --sm-badge-secondary-text: #80CBC4;
                --sm-link-badge-bg: var(--hubitat-light-blue, #203b46);
                --sm-link-badge-hover: #2c5062;
                --sm-link-badge-border: #4b7a99;
                --sm-popup-bg: var(--surface-overlay, #262626);
                --sm-input-bg: var(--surface-ground, #121212);
                --sm-btn-secondary-bg: var(--hubitat-neutral-15, #393941);
                --sm-btn-secondary-text: var(--text-color, rgba(255, 255, 255, 0.87));
            }
        </style>
    """
}

//****  JS for Table  ****//
String loadCSS() {
    return """
        <style>
            .mdl-data-table {
                width: 100%;
                border-collapse: collapse;
                border: 1px solid var(--sm-border);
                background-color: var(--sm-surface);
                color: var(--sm-text);
                box-shadow: 0 2px 5px rgba(0,0,0,0.1);
                border-radius: 4px;
                overflow: hidden;
                margin-bottom: 20px;
            }
            .mdl-data-table thead {
                background-color: var(--sm-header-bg);
            }
            .mdl-data-table th {
                font-size: 14px !important;
                font-weight: 500;
                color: var(--sm-text-muted);
                padding: 8px !important;
                text-align: center;
                border-bottom: 2px solid var(--sm-border);
                border-right: 1px solid var(--sm-border);
            }
            th.prominent-border-right,
            td.prominent-border-right {
                border-right: 1px solid gray !important;
            }
            td.prominent-border-bottom {
                border-bottom: 1px solid gray !important;
            }
            .mdl-data-table td {
                font-size: 14px !important;
                padding: 6px 4px !important;
                text-align: center;
                color: var(--sm-text);
                border-bottom: 1px solid var(--sm-border-light);
                border-right: 1px solid var(--sm-border-light);
            }
            td.no-group-highlight {
                background-color: inherit !important;
            }
            .mdl-data-table tbody tr:hover {
                background-color: inherit !important;
            }
            .device-section {
                font-weight: 500;
            }
            .device-link a {
                color: #2196F3;
                text-decoration: none;
                font-weight: 500;
            }
            .device-link a:hover {
                text-decoration: underline;
            }
            tr.schedule-group-primary td.group-highlight {
                background-color: rgba(33, 150, 243, 0.12);
                border-top: 2px solid rgba(33, 150, 243, 0.45) !important;
            }
            tr.schedule-group-secondary td.group-highlight {
                background-color: rgba(33, 150, 243, 0.08);
                border-bottom: 2px solid rgba(33, 150, 243, 0.45) !important;
            }
            .schedule-time-wrapper {
                display: flex;
                flex-direction: column;
                gap: 4px;
                align-items: center;
            }
            .schedule-badge {
                display: inline-block;
                padding: 2px 8px;
                border-radius: 12px;
                font-size: 11px;
                font-weight: 600;
                color: var(--sm-badge-text);
                background-color: rgba(13, 71, 161, 0.15);
                text-transform: uppercase;
                letter-spacing: 0.5px;
            }
            .schedule-badge-active {
                color: var(--sm-badge-active-text);
                background-color: rgba(76, 175, 80, 0.25);
            }
            .schedule-badge-secondary {
                color: var(--sm-badge-secondary-text);
                background-color: rgba(0, 150, 136, 0.18);
            }
            .schedule-run-indicator {
                display: inline-flex;
                align-items: center;
                gap: 4px;
                padding: 2px 6px;
                border-radius: 10px;
                font-size: 10px;
                font-weight: 600;
                color: var(--sm-badge-active-text);
                background-color: rgba(76, 175, 80, 0.2);
                text-transform: uppercase;
                letter-spacing: 0.4px;
            }
            .schedule-run-indicator iconify-icon {
                font-size: 14px;
            }
            .link-group-badge {
                display: inline-flex;
                align-items: center;
                justify-content: center;
                min-width: 24px;
                height: 24px;
                padding: 0 6px;
                border: 1px solid var(--sm-link-badge-border);
                border-radius: 12px;
                color: var(--sm-badge-text);
                background-color: var(--sm-link-badge-bg);
                font-size: 12px;
                font-weight: 700;
                line-height: 1;
                cursor: pointer;
                vertical-align: middle;
            }
            .link-group-badge:hover {
                background-color: var(--sm-link-badge-hover);
            }
            .link-controls {
                display: inline-flex;
                align-items: center;
                justify-content: center;
                gap: 3px;
                white-space: nowrap;
            }
            .link-controls > div {
                display: inline-block;
            }
            .link-controls > .form-group {
                display: none !important;
            }
            .mdl-cell .mdl-textfield div {
              white-space: normal !important;
            }

            /* Popup styles */
            .popup-overlay {
                position: fixed;
                top: 0;
                left: 0;
                width: 100%;
                height: 100%;
                background-color: rgba(0, 0, 0, 0.5);
                display: none;
                justify-content: center;
                align-items: center;
                z-index: 1000;
            }
            .popup-container {
                background-color: var(--sm-popup-bg);
                color: var(--sm-text);
                border-radius: 8px;
                box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
                padding: 20px;
                max-width: 400px;
                width: 90%;
                position: relative;
            }
            .popup-title {
                font-size: 18px;
                font-weight: 500;
                color: var(--sm-text-strong);
                margin-bottom: 15px;
                padding-bottom: 10px;
                border-bottom: 1px solid var(--sm-border-light);
            }
            .popup-content {
                margin-bottom: 20px;
            }
            .popup-buttons {
                display: flex;
                justify-content: flex-end;
                gap: 10px;
            }
            .popup-btn {
                padding: 8px 16px;
                border-radius: 4px;
                font-size: 14px;
                font-weight: 500;
                cursor: pointer;
                border: none;
                outline: none;
            }
            .popup-btn-primary {
                background-color: #2196F3;
                color: white;
            }
            .popup-btn-secondary {
                background-color: var(--sm-btn-secondary-bg);
                color: var(--sm-btn-secondary-text);
            }
            .popup-close {
                position: absolute;
                top: 15px;
                right: 15px;
                font-size: 20px;
                cursor: pointer;
                color: #9E9E9E;
            }
            .popup-input {
                width: 100%;
                padding: 10px;
                border-radius: 4px;
                border: 1px solid var(--sm-border);
                background-color: var(--sm-input-bg);
                color: var(--sm-text);
                font-size: 14px;
                margin-bottom: 10px;
            }
            .popup-label {
                display: block;
                font-size: 14px;
                color: var(--sm-label);
                margin-bottom: 5px;
            }
        </style>
    """
}

//****  CSS for Table  ****//
String loadScript() {
    return """
        <script src='https://code.iconify.design/iconify-icon/1.0.0/iconify-icon.min.js'></script>
        <script>
            // Remove some extra whitespace around Hubitat 'paragraph'
            document.querySelectorAll('.mdl-cell.mdl-textfield > div').forEach(el => {
                el.style.removeProperty('white-space');
            });

            // Popup system
            function showPopup(title, content, submitCallback, submitLabel) {
                // Create popup elements
                const overlay = document.createElement('div');
                overlay.className = 'popup-overlay';

                const container = document.createElement('div');
                container.className = 'popup-container';

                const closeBtn = document.createElement('div');
                closeBtn.className = 'popup-close';
                closeBtn.innerHTML = '&times;';
                closeBtn.onclick = hidePopup;

                const titleEl = document.createElement('div');
                titleEl.className = 'popup-title';
                titleEl.innerText = title;

                const contentEl = document.createElement('div');
                contentEl.className = 'popup-content';
                contentEl.innerHTML = content;

                const buttonsEl = document.createElement('div');
                buttonsEl.className = 'popup-buttons';

                const cancelBtn = document.createElement('button');
                cancelBtn.className = 'popup-btn popup-btn-secondary';
                cancelBtn.innerText = submitCallback ? 'Cancel' : 'Close';
                cancelBtn.onclick = hidePopup;

                // Build popup structure
                buttonsEl.appendChild(cancelBtn);
                if (submitCallback) {
                    const submitBtn = document.createElement('button');
                    submitBtn.className = 'popup-btn popup-btn-primary';
                    submitBtn.innerText = submitLabel || 'Submit';
                    submitBtn.onclick = function() {
                        submitCallback(overlay);
                    };
                    buttonsEl.appendChild(submitBtn);
                }

                container.appendChild(closeBtn);
                container.appendChild(titleEl);
                container.appendChild(contentEl);
                container.appendChild(buttonsEl);

                overlay.appendChild(container);

                // Add to document and show
                document.body.appendChild(overlay);
                setTimeout(() => {
                    overlay.style.display = 'flex';
                    // Focus the first input if exists
                    const firstInput = overlay.querySelector('input, select');
                    if (firstInput) firstInput.focus();
                }, 10);

                return overlay;
            }

            function hidePopup() {
                const overlays = document.querySelectorAll('.popup-overlay');
                overlays.forEach(overlay => {
                    overlay.style.display = 'none';
                    setTimeout(() => {
                        overlay.remove();
                    }, 300);
                });
            }

            // Confirmation for a Hubitat button: clicks the button only if the user continues
            function confirmButtonClick(buttonEl, title, message) {
                showPopup(title, '<p>' + escapeHtml(message) + '</p>', () => {
                    hidePopup();
                    buttonClick(buttonEl);
                }, 'Continue');
            }

            function escapeHtml(value) {
                const element = document.createElement('div');
                element.textContent = value == null ? '' : String(value);
                return element.innerHTML;
            }

            function escapeAttr(value) {
                return escapeHtml(value).replace(/"/g, '&quot;').replace(/'/g, '&#39;');
            }

            function linkedScheduleGroupPopup(deviceId, scheduleId, groupLabel) {
                const url = '/apps/api/${app.id}/getLinkedScheduleGroup?access_token=${state.accessToken}' +
                    '&deviceId=' + encodeURIComponent(deviceId) + '&scheduleId=' + encodeURIComponent(scheduleId) +
                    '&_=' + Date.now();

                fetch(url)
                    .then(response => {
                        if (!response.ok) throw new Error('Request failed with status ' + response.status);
                        return response.json();
                    })
                    .then(result => {
                        const members = Array.isArray(result.members) ? result.members : [];
                        let content = '<p style="font-size:13px;color:var(--sm-label, #616161);margin:0 0 12px">Schedules in this group stay synchronized.</p>';

                        if (members.length === 0) {
                            content += '<p style="font-size:13px;color:var(--sm-help, #757575)">No linked schedules were found.</p>';
                        } else {
                            content += '<div style="border:1px solid var(--sm-border, #E0E0E0);border-radius:4px;overflow:hidden">';
                            members.forEach((member, index) => {
                                const background = member.current ? 'background:var(--sm-link-badge-bg, #E3F2FD);' : '';
                                const border = index > 0 ? 'border-top:1px solid var(--sm-border-light, #EEEEEE);' : '';
                                const currentLabel = member.current ? ' <span style="font-size:11px;color:var(--sm-badge-text, #1565C0)">(this schedule)</span>' : '';
                                content += '<div style="display:flex;justify-content:space-between;gap:16px;padding:9px 10px;' + background + border + '">' +
                                    '<span style="text-align:left;font-weight:' + (member.current ? '600' : '400') + '">' + escapeHtml(member.device) + currentLabel + '</span>' +
                                    '<span style="text-align:right;color:var(--sm-label, #616161);white-space:nowrap">' + escapeHtml(member.time) + '</span>' +
                                    '</div>';
                            });
                            content += '</div>';
                        }

                        showPopup('Linked Schedule Group ' + groupLabel, content, null);
                    })
                    .catch(error => {
                        console.error('Error fetching linked schedule group:', error);
                        showPopup('Linked Schedule Group ' + groupLabel, '<p style="color:var(--sm-error, #C62828)">Unable to load linked schedules.</p>', null);
                    });
            }

            function refreshScheduleTable() {
                var xhr = new XMLHttpRequest();
                var cacheBuster = new Date().getTime();
                xhr.open('GET', '/apps/api/${app.id}/getScheduleTable?access_token=${state.accessToken}&_=' + cacheBuster, true);
                xhr.onreadystatechange = function() {
                    if (xhr.readyState === 4) {
                        if (xhr.status === 200) {
                            var wrapper = document.getElementById('schedule-table-wrapper');
                            if (wrapper) {
                                wrapper.innerHTML = xhr.responseText;
                                if (window.Iconify && typeof window.Iconify.scan === 'function') {
                                    window.Iconify.scan(wrapper);
                                }
                            } else {
                                window.location.reload();
                            }
                        } else {
                            console.error('Failed to refresh schedule table', xhr.status);
                            window.location.reload();
                        }
                    }
                };
                xhr.send();
            }

            // Time input popup
            function editStartTimePopup(deviceId, scheduleId, currentValue, timeType) {
                const effectiveTimeType = timeType || null;
                const content = `
                    <label class="popup-label">Enter Desired Time</label>
                    <input type="time" class="popup-input" id="timeInput" value="\${currentValue || ''}">
                    <p style="font-size:12px;color:var(--sm-help, #757575);margin-top:5px;">Applies to all checked days for this device.</p>
                `;

                showPopup("Set Schedule Time", content, (popup) => {
                    const input = popup.querySelector('#timeInput');
                    if (input.value) {
                        // Send request to hubitat app api to handle state change
                        var xhr = new XMLHttpRequest();
                        xhr.open('POST', '/apps/api/${app.id}/updateTime?access_token=${state.accessToken}', true);
                        xhr.setRequestHeader('Content-Type', 'application/json');

                        var data = JSON.stringify({
                            deviceId: deviceId,
                            scheduleId: scheduleId,
                            startTime: input.value,
                            timeType: effectiveTimeType
                        });

                        xhr.onreadystatechange = function() {
                            if (xhr.readyState === 4 && xhr.status === 200) {
                                // When successful, update the input field in the table so we don't need to page refresh
                                const suffix = effectiveTimeType ? "|" + effectiveTimeType : "";
                                refreshScheduleTable();
                            }
                        };

                        xhr.send(data);
                    }
                    hidePopup();
                });
            }

            // Offset input popup
            function newOffsetPopup(deviceId, scheduleId, currentValue, timeType) {
                const effectiveTimeType = timeType || null;
                const content = `
                    <label class="popup-label">Enter +/- Offset time (in minutes)</label>
                    <input type="number" class="popup-input" id="offsetInput" value="\${currentValue || '0'}">
                    <p style="font-size:12px;color:var(--sm-help, #757575);margin-top:5px;">Examples: 30, -30, or -90. Applied to Sunrise/Sunset or Hub Variable time.</p>
                `;

                showPopup("Set Time Offset", content, (popup) => {
                    const input = popup.querySelector('#offsetInput');
                    if (input.value !== '') {
                        // Send request to hubitat app api to handle state change
                        var xhr = new XMLHttpRequest();
                        xhr.open('POST', '/apps/api/${app.id}/updateOffset?access_token=${state.accessToken}', true);
                        xhr.setRequestHeader('Content-Type', 'application/json');

                        var data = JSON.stringify({
                            deviceId: deviceId,
                            scheduleId: scheduleId,
                            offset: input.value,
                            timeType: effectiveTimeType
                        });

                        xhr.onreadystatechange = function() {
                            if (xhr.readyState === 4 && xhr.status === 200) {
                                // When successful, update the input field in the table so we don't need to page refresh
                                const jsonResponse = JSON.parse(xhr.responseText);
                                const newStartTime = jsonResponse.startTime;
                                const varType = jsonResponse.varType;
                                const responseTimeType = jsonResponse.timeType || effectiveTimeType;

                                const suffix = responseTimeType ? "|" + responseTimeType : "";

                                var idPrefix = "";
                                if (varType === "hubVariable") {
                                    idPrefix = "selectVariableStartTime|";
                                } else {
                                    idPrefix = "editStartTime|";
                                }

                                refreshScheduleTable();
                            }
                        };

                        xhr.send(data);
                    }
                    hidePopup();
                });
            }
            // Dimmer level / shade position popup
            function desiredLevelPopup(deviceId, scheduleId, currentValue, deviceType) {
                const isShade = deviceType === "Shade";
                const valueName = isShade ? "Shade Position" : "Dimmer Level";
                const helpText = isShade
                    ? "Set the desired shade position: 0 = fully closed, 100 = fully open."
                    : "Set the desired brightness level when the dimmer turns on.";

                const content = `
                    <label class="popup-label">Enter \${valueName} (0-100)</label>
                    <input type="number" class="popup-input" id="levelInput" value="\${currentValue || '100'}" min="0" max="100">
                    <p style="font-size:12px;color:var(--sm-help, #757575);margin-top:5px;">\${helpText}</p>
                `;

                showPopup("Set " + valueName, content, (popup) => {
                    const input = popup.querySelector('#levelInput');
                    if (input.value !== '' && input.value >= 0 && input.value <= 100) {
                        // Send request to hubitat app api to handle state change
                        var xhr = new XMLHttpRequest();
                        xhr.open('POST', '/apps/api/${app.id}/updateDesiredLevel?access_token=${state.accessToken}', true);
                        xhr.setRequestHeader('Content-Type', 'application/json');

                        var data = JSON.stringify({
                            deviceId: deviceId,
                            scheduleId: scheduleId,
                            level: input.value
                        });

                        xhr.onreadystatechange = function() {
                            if (xhr.readyState === 4 && xhr.status === 200) {
                                refreshScheduleTable();
                            }
                        };

                        xhr.send(data);
                    }
                    hidePopup();
                });
            }

            // Hub Variable popup
            function selectVariableStartTimePopup(deviceId, scheduleId, currentValue, timeType) {
                const effectiveTimeType = timeType || null;
                const fetchOptions = () => {
                    return fetch('/apps/api/${app.id}/getHubVariableOptions?access_token=${state.accessToken}')
                        .then(response => response.json())
                        .catch(error => {
                            console.error('Error fetching variable options:', error);
                            return {};
                        });
                };

                fetchOptions().then(options => {
                    console.log("fetched options: " + options)
                    // Create a select dropdown from the options
                    let optionsHtml = '<label class="popup-label">Select Hub Variable</label>';
                    optionsHtml += '<select class="popup-input" id="variableSelect">';

                    // Add options from the server
                    for (const [key, value] of Object.entries(options)) {
                        const selected = currentValue === key ? 'selected' : '';
                        optionsHtml += '<option value="' + key + '" ' + selected + '>' + value + '</option>';
                    }

                    optionsHtml += '</select>';
                    optionsHtml += '<p style="font-size:12px;color:var(--sm-help, #757575);margin-top:5px;">Select a Hub Variable to use as the schedule time.</p>';

                    showPopup("Select Hub Variable", optionsHtml, (popup) => {
                        const input = popup.querySelector('#variableSelect');
                        if (input.value) {
                            // Send request to hubitat app api to handle state change
                            var xhr = new XMLHttpRequest();
                            xhr.open('POST', '/apps/api/${app.id}/updateHubVariable?access_token=${state.accessToken}', true);
                            xhr.setRequestHeader('Content-Type', 'application/json');

                            var data = JSON.stringify({
                                deviceId: deviceId,
                                scheduleId: scheduleId,
                                hubVariable: input.value,
                                timeType: effectiveTimeType
                            });

                            xhr.onreadystatechange = function() {
                                if (xhr.readyState === 4 && xhr.status === 200) {
                                    // When successful, update the input field in the table so we don't need to page refresh
                                    const jsonResponse = JSON.parse(xhr.responseText);
                                    const newStartTime = jsonResponse.startTime;
                                    const responseTimeType = jsonResponse.timeType || effectiveTimeType;
                                    const suffix = responseTimeType ? "|" + responseTimeType : "";

                                    refreshScheduleTable();
                                }
                            };

                            xhr.send(data);
                        }
                        hidePopup();
                    });
                });
            }
            // Copy schedule to other devices popup
            function copySchedulePopup(deviceId, scheduleId) {
                fetch('/apps/api/${app.id}/getCopyTargetDevices?access_token=${state.accessToken}&deviceId=' + deviceId)
                    .then(response => response.json())
                    .then(targetDevices => {
                        const entries = Object.entries(targetDevices);
                        let content;
                        if (entries.length === 0) {
                            content = '<p style="font-size:13px;color:var(--sm-help, #757575);">No other devices of the same type are available to copy this schedule to.</p>';
                        } else {
                            content = '<label class="popup-label">Copy this schedule to:</label>';
                            content += '<div style="max-height:220px;overflow-y:auto;text-align:left;margin-top:8px;">';
                            entries.forEach(([id, label]) => {
                                content += '<div style="padding:4px 0"><label style="cursor:pointer"><input type="checkbox" class="copyTargetCheckbox" value="' + id + '" style="margin-right:8px">' + label + '</label></div>';
                            });
                            content += '</div>';
                            content += '<div style="margin-top:10px;padding-top:10px;border-top:1px solid var(--sm-border, #E0E0E0)"><label style="cursor:pointer;font-weight:500"><input type="checkbox" id="keepInSyncCheckbox" style="margin-right:8px">Keep these in sync</label></div>';
                            content += '<p style="font-size:12px;color:var(--sm-help, #757575);margin-top:5px;">Unchecked: creates an independent one-time copy on each device you check.<br>Checked: links this schedule with the devices you check - editing the time, days, or desired value on any one of them will automatically update all the others. You still need to click Done/Update to save.</p>';
                        }

                        showPopup("Copy Schedule To Other Devices", content, (popup) => {
                            const checked = Array.from(popup.querySelectorAll('.copyTargetCheckbox:checked')).map(cb => cb.value);
                            const keepInSync = popup.querySelector('#keepInSyncCheckbox')?.checked || false;
                            if (checked.length > 0) {
                                var xhr = new XMLHttpRequest();
                                xhr.open('POST', '/apps/api/${app.id}/copyScheduleToDevices?access_token=${state.accessToken}', true);
                                xhr.setRequestHeader('Content-Type', 'application/json');
                                var data = JSON.stringify({
                                    deviceId: deviceId,
                                    scheduleId: scheduleId,
                                    targetDeviceIds: checked,
                                    link: keepInSync
                                });
                                xhr.onreadystatechange = function() {
                                    if (xhr.readyState === 4 && xhr.status === 200) {
                                        const result = JSON.parse(xhr.responseText);
                                        if (Array.isArray(result.skipped) && result.skipped.length > 0) {
                                            const details = result.skipped.map(entry => '<li>' + escapeHtml(entry.device) + ': ' + escapeHtml(entry.reason) + '</li>').join('');
                                            showPopup('Some targets were skipped', '<ul style="text-align:left;margin:0;padding-left:20px">' + details + '</ul>', null);
                                        }
                                        refreshScheduleTable();
                                    }
                                };
                                xhr.send(data);
                            }
                            hidePopup();
                        });
                    })
                    .catch(error => {
                        console.error('Error fetching devices for copy:', error);
                    });
            }

            // Button action + number popup
            function buttonConfigPopup(deviceId, scheduleId, currentAction, currentNumber, actionList, buttonCount) {
                const actions = actionList ? actionList.split(',') : [];
                if (actions.length === 0) {
                    showPopup('Button', '<p style="color:var(--sm-error, #C62828)">This device has no push, hold, doubleTap or release commands.</p>', null);
                    return;
                }
                let content = '<label class="popup-label">Action</label><select class="popup-input" id="buttonActionSelect">';
                actions.forEach(a => {
                    content += '<option value="' + escapeAttr(a) + '"' + (a === currentAction ? ' selected' : '') + '>' + escapeHtml(a) + '</option>';
                });
                content += '</select><label class="popup-label" style="margin-top:10px;display:block">Button number</label><select class="popup-input" id="buttonNumberSelect">';
                for (let n = 1; n <= buttonCount; n++) {
                    content += '<option value="' + n + '"' + (n === Number(currentNumber) ? ' selected' : '') + '>button ' + n + '</option>';
                }
                content += '</select>';

                showPopup('Button Action', content, (popup) => {
                    var xhr = new XMLHttpRequest();
                    xhr.open('POST', '/apps/api/${app.id}/updateButtonConfig?access_token=${state.accessToken}', true);
                    xhr.setRequestHeader('Content-Type', 'application/json');
                    var data = JSON.stringify({
                        deviceId: deviceId,
                        scheduleId: scheduleId,
                        buttonAction: popup.querySelector('#buttonActionSelect').value,
                        buttonNumber: popup.querySelector('#buttonNumberSelect').value
                    });
                    xhr.onreadystatechange = function() {
                        if (xhr.readyState === 4 && xhr.status === 200) {
                            refreshScheduleTable();
                        }
                    };
                    xhr.send(data);
                    hidePopup();
                });
            }

            // Lock / garage door action popup
            const ACTION_CHOICES = {
                lock: { title: 'Lock Action', endpoint: 'updateLockAction', field: 'lockAction', options: ['lock', 'unlock'] },
                door: { title: 'Door Action', endpoint: 'updateDoorAction', field: 'doorAction', options: ['open', 'close'] }
            };
            function actionChoicePopup(deviceId, scheduleId, kind, currentValue) {
                const choice = ACTION_CHOICES[kind];
                let content = '<label class="popup-label">Action</label><select class="popup-input" id="actionChoiceSelect">';
                choice.options.forEach(o => {
                    content += '<option value="' + o + '"' + (o === currentValue ? ' selected' : '') + '>' + o + '</option>';
                });
                content += '</select>';
                showPopup(choice.title, content, (popup) => {
                    var xhr = new XMLHttpRequest();
                    xhr.open('POST', '/apps/api/${app.id}/' + choice.endpoint + '?access_token=${state.accessToken}', true);
                    xhr.setRequestHeader('Content-Type', 'application/json');
                    var data = { deviceId: deviceId, scheduleId: scheduleId };
                    data[choice.field] = popup.querySelector('#actionChoiceSelect').value;
                    xhr.onreadystatechange = function() {
                        if (xhr.readyState === 4 && xhr.status === 200) {
                            refreshScheduleTable();
                        }
                    };
                    xhr.send(JSON.stringify(data));
                    hidePopup();
                });
            }

            // Custom command popup: pick any device command and fill in its parameters
            function customCommandPopup(deviceId, scheduleId) {
                const url = '/apps/api/${app.id}/getCustomCommands?access_token=${state.accessToken}' +
                    '&deviceId=' + encodeURIComponent(deviceId) + '&scheduleId=' + encodeURIComponent(scheduleId) +
                    '&_=' + Date.now();

                fetch(url)
                    .then(response => {
                        if (!response.ok) throw new Error('Request failed with status ' + response.status);
                        return response.json();
                    })
                    .then(result => {
                        if (!result.success) {
                            showPopup('Custom Command', '<p style="color:var(--sm-error, #C62828)">' + escapeHtml(result.error || 'Unable to load commands.') + '</p>', null);
                            return;
                        }

                        const commands = Array.isArray(result.commands) ? result.commands : [];
                        const current = result.current || {};
                        const currentArgs = Array.isArray(current.args) ? current.args : [];

                        let content = '<label class="popup-label">Command</label>';
                        content += '<select class="popup-input" id="customCommandSelect">';
                        content += '<option value="">Select a command</option>';
                        commands.forEach(command => {
                            const selected = command.name === current.command ? ' selected' : '';
                            content += '<option value="' + escapeAttr(command.name) + '"' + selected + '>' + escapeHtml(command.name) + '</option>';
                        });
                        content += '</select>';
                        content += '<div id="customCommandParams" style="text-align:left"></div>';
                        content += '<p id="customCommandError" style="color:var(--sm-error, #C62828);font-size:13px;margin-top:8px;display:none"></p>';

                        const popup = showPopup('Custom Command for ' + (result.device || 'Device'), content, (popupEl) => {
                            const select = popupEl.querySelector('#customCommandSelect');
                            const errorEl = popupEl.querySelector('#customCommandError');
                            if (!select.value) {
                                errorEl.textContent = 'Select a command.';
                                errorEl.style.display = 'block';
                                return;
                            }
                            const args = Array.from(popupEl.querySelectorAll('.customCommandArg')).map(input => input.value);

                            var xhr = new XMLHttpRequest();
                            xhr.open('POST', '/apps/api/${app.id}/updateCustomCommand?access_token=${state.accessToken}', true);
                            xhr.setRequestHeader('Content-Type', 'application/json');
                            xhr.onreadystatechange = function() {
                                if (xhr.readyState !== 4) return;
                                let response = null;
                                try { response = JSON.parse(xhr.responseText); } catch (e) { response = null; }
                                if (xhr.status === 200 && response && response.success) {
                                    hidePopup();
                                    refreshScheduleTable();
                                } else {
                                    errorEl.textContent = (response && response.error) ? response.error : 'Unable to save command.';
                                    errorEl.style.display = 'block';
                                }
                            };
                            xhr.send(JSON.stringify({
                                deviceId: deviceId,
                                scheduleId: scheduleId,
                                command: select.value,
                                args: args
                            }));
                        });

                        const renderParams = (useCurrentArgs) => {
                            const select = popup.querySelector('#customCommandSelect');
                            const container = popup.querySelector('#customCommandParams');
                            const command = commands.find(c => c.name === select.value);
                            const params = command && Array.isArray(command.params) ? command.params : [];
                            let html = '';
                            if (command && params.length === 0) {
                                html = '<p style="font-size:12px;color:var(--sm-help, #757575);margin-top:8px">This command has no parameters.</p>';
                            }
                            params.forEach((param, index) => {
                                const value = useCurrentArgs && index < currentArgs.length && currentArgs[index] != null ? String(currentArgs[index]) : '';
                                const requiredMark = param.required ? ' <span style="color:var(--sm-error, #C62828)">*</span>' : '';
                                html += '<label class="popup-label" style="margin-top:10px">' + escapeHtml(param.name) + requiredMark +
                                    ' <span style="font-weight:normal;color:var(--sm-help, #757575);font-size:12px">(' + escapeHtml(String(param.type).toLowerCase()) + ')</span></label>';
                                if (param.type === 'ENUM' && Array.isArray(param.options) && param.options.length > 0) {
                                    html += '<select class="popup-input customCommandArg" data-index="' + index + '">';
                                    html += '<option value=""' + (value === '' ? ' selected' : '') + '>' + (param.required ? 'Select a value' : 'None') + '</option>';
                                    param.options.forEach(option => {
                                        const selected = option.value === value ? ' selected' : '';
                                        html += '<option value="' + escapeAttr(option.value) + '"' + selected + '>' + escapeHtml(option.label) + '</option>';
                                    });
                                    html += '</select>';
                                } else if (param.type === 'NUMBER' || param.type === 'DECIMAL') {
                                    const min = param.min != null ? ' min="' + escapeAttr(param.min) + '"' : '';
                                    const max = param.max != null ? ' max="' + escapeAttr(param.max) + '"' : '';
                                    html += '<input type="number" step="any" class="popup-input customCommandArg" data-index="' + index + '" value="' + escapeAttr(value) + '"' + min + max + '>';
                                } else {
                                    html += '<input type="text" class="popup-input customCommandArg" data-index="' + index + '" value="' + escapeAttr(value) + '">';
                                }
                                if (param.description) {
                                    html += '<p style="font-size:12px;color:var(--sm-help, #757575);margin-top:3px">' + escapeHtml(param.description) + '</p>';
                                }
                            });
                            container.innerHTML = html;
                            popup.querySelector('#customCommandError').style.display = 'none';
                        };

                        popup.querySelector('#customCommandSelect').addEventListener('change', () => renderParams(false));
                        renderParams(true);
                    })
                    .catch(error => {
                        console.error('Error fetching custom commands:', error);
                        showPopup('Custom Command', '<p style="color:var(--sm-error, #C62828)">Unable to load commands.</p>', null);
                    });
            }

        </script>
    """
}

//****  Main Table  ****//

String displayTable() {
    // Tracks (deviceId, scheduleId) pairs touched by the flag-processing blocks below,
    // so linked schedules (see syncLinkedSchedules) get mirrored once everything settles.
    def touchedSchedules = []

    // Sunday - Saturday Check Boxes
    if (state.sunCheckedBox) {
        def (deviceId, scheduleId) = state.sunCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sun = true
        state.remove("sunCheckedBox")
    } else if (state.sunUnCheckedBox) {
        def (deviceId, scheduleId) = state.sunUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sun = false
        state.remove("sunUnCheckedBox")
    }

    if (state.monCheckedBox) {
        def (deviceId, scheduleId) = state.monCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].mon = true
        state.remove("monCheckedBox")
    } else if (state.monUnCheckedBox) {
        def (deviceId, scheduleId) = state.monUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].mon = false
        state.remove("monUnCheckedBox")
    }

    if (state.tueCheckedBox) {
        def (deviceId, scheduleId) = state.tueCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].tue = true
        state.remove("tueCheckedBox")
    } else if (state.tueUnCheckedBox) {
        def (deviceId, scheduleId) = state.tueUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].tue = false
        state.remove("tueUnCheckedBox")
    }

    if (state.wedCheckedBox) {
        def (deviceId, scheduleId) = state.wedCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].wed = true
        state.remove("wedCheckedBox")
    } else if (state.wedUnCheckedBox) {
        def (deviceId, scheduleId) = state.wedUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].wed = false
        state.remove("wedUnCheckedBox")
    }

    if (state.thuCheckedBox) {
        def (deviceId, scheduleId) = state.thuCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].thu = true
        state.remove("thuCheckedBox")
    } else if (state.thuUnCheckedBox) {
        def (deviceId, scheduleId) = state.thuUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].thu = false
        state.remove("thuUnCheckedBox")
    }

    if (state.friCheckedBox) {
        def (deviceId, scheduleId) = state.friCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].fri = true
        state.remove("friCheckedBox")
    } else if (state.friUnCheckedBox) {
        def (deviceId, scheduleId) = state.friUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].fri = false
        state.remove("friUnCheckedBox")
    }

    if (state.satCheckedBox) {
        def (deviceId, scheduleId) = state.satCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sat = true
        state.remove("satCheckedBox")
    } else if (state.satUnCheckedBox) {
        def (deviceId, scheduleId) = state.satUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sat = false
        state.remove("satUnCheckedBox")
    }

    if (state.pauseCheckedBox) {
        def (deviceId, scheduleId) = state.pauseCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].pause = true
        state.remove("pauseCheckedBox")
    } else if (state.pauseUnCheckedBox) {
        def (deviceId, scheduleId) = state.pauseUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].pause = false
        state.remove("pauseUnCheckedBox")
    }

    // Sunrise/Sunset
    if (state.sunTimeCheckedBox) {
        def (deviceId, scheduleId) = state.sunTimeCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sunTime = true
        state.remove("sunTimeCheckedBox")
    } else if (state.sunTimeUnCheckedBox) {
        def (deviceId, scheduleId) = state.sunTimeUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sunTime = false
        state.remove("sunTimeUnCheckedBox")
    }

    if (state.sunsetCheckedBox) {
        def (deviceId, scheduleId) = state.sunsetCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sunset = true
        state.remove("sunsetCheckedBox")
    } else if (state.sunsetUnCheckedBox) {
        def (deviceId, scheduleId) = state.sunsetUnCheckedBox.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].sunset = false
        state.remove("sunsetUnCheckedBox")
    }

    // Variable time
    if (state.useVariableTimeChecked) {
        def (deviceId, scheduleId) = state.useVariableTimeChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].useVariableTime = true
        state.remove("useVariableTimeChecked")
    } else if (state.useVariableTimeUnChecked) {
        def (deviceId, scheduleId) = state.useVariableTimeUnChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        state.devices[deviceId].schedules[scheduleId].useVariableTime = false
        state.remove("useVariableTimeUnChecked")
    }

    if (state.toggleEarlierLater) {
        def (deviceId, scheduleId) = state.toggleEarlierLater.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        def current = (schedule.earlierLater ?: "select").toString().toLowerCase()

        String nextValue
        if (current == "select") {
            nextValue = "earlier"
        } else if (current == "earlier") {
            nextValue = "later"
        } else {
            nextValue = "select"
        }
        schedule.earlierLater = nextValue
        ensureSecondaryTimeConfig(schedule)
        state.remove("toggleEarlierLater")
    }

    if (state.sunTimeSecondaryChecked) {
        def (deviceId, scheduleId) = state.sunTimeSecondaryChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        def secondary = ensureSecondaryTimeConfig(schedule)
        secondary.sunTime = true
        secondary.useVariableTime = false
        state.remove("sunTimeSecondaryChecked")
    } else if (state.sunTimeSecondaryUnChecked) {
        def (deviceId, scheduleId) = state.sunTimeSecondaryUnChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        ensureSecondaryTimeConfig(schedule).sunTime = false
        state.remove("sunTimeSecondaryUnChecked")
    }

    if (state.sunsetSecondaryChecked) {
        def (deviceId, scheduleId) = state.sunsetSecondaryChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        ensureSecondaryTimeConfig(schedule).sunset = true
        state.remove("sunsetSecondaryChecked")
    } else if (state.sunsetSecondaryUnChecked) {
        def (deviceId, scheduleId) = state.sunsetSecondaryUnChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        ensureSecondaryTimeConfig(schedule).sunset = false
        state.remove("sunsetSecondaryUnChecked")
    }

    if (state.useVariableTimeSecondaryChecked) {
        def (deviceId, scheduleId) = state.useVariableTimeSecondaryChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        def secondary = ensureSecondaryTimeConfig(schedule)
        secondary.useVariableTime = true
        secondary.sunTime = false
        state.remove("useVariableTimeSecondaryChecked")
    } else if (state.useVariableTimeSecondaryUnChecked) {
        def (deviceId, scheduleId) = state.useVariableTimeSecondaryUnChecked.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId].schedules[scheduleId]
        ensureSecondaryTimeConfig(schedule).useVariableTime = false
        state.remove("useVariableTimeSecondaryUnChecked")
    }

    // Add/Remove Run Times
    if (state.addRunTime) {
        def deviceId = state.addRunTime
        state.devices[deviceId].schedules[UUID.randomUUID().toString()] = newScheduleFor(state.devices[deviceId].capability)
        state.remove("addRunTime")
    }

    if (state.removeRunTime){
        def (deviceId, scheduleId) = state.removeRunTime.tokenize('|')
        state.devices[deviceId].schedules.remove(scheduleId)
        clearOrphanedLinkGroups()

        if (state.devices[deviceId].schedules.size() == 0) {
            state.devices[deviceId].schedules[UUID.randomUUID().toString()] = newScheduleFor(state.devices[deviceId].capability)
        }
        state.remove("removeRunTime")
    }

    if (state.toggleSkipComparison) {
        def (deviceId, scheduleId) = state.toggleSkipComparison.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        def schedule = state.devices[deviceId]?.schedules?.get(scheduleId)
        if (schedule) {
            String current = (schedule.skipComparison ?: "select").toString().toLowerCase()
            if (current == "-") {
                current = "select"
            }
            List<String> options = ["select", "greater", "less"]
            int currentIndex = options.indexOf(current)
            if (currentIndex == -1) {
                currentIndex = 0
            }
            int nextIndex = (currentIndex + 1) % options.size()
            schedule.skipComparison = options[nextIndex]
        }
        state.remove("toggleSkipComparison")
    }

    if (state.restoreToggle){
        def (deviceId, scheduleId) = state.restoreToggle.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]

        // An explicit choice replaces any restore setting saved from before the device became Custom
        state.devices[deviceId].schedules[scheduleId].remove("restoreBeforeCustom")
        if (state.devices[deviceId].schedules[scheduleId].restore) {
            state.devices[deviceId].schedules[scheduleId].restore = false
        } else {
            state.devices[deviceId].schedules[scheduleId].restore = true
        }

        state.remove("restoreToggle")
    }

    // Detach this device's schedule from its linked group. Does not touch the siblings
    // still in the group, and does not remove the schedule itself - just unlinks it.
    if (state.unlinkSchedule) {
        def (deviceId, scheduleId) = state.unlinkSchedule.tokenize('|')
        def schedule = state.devices[deviceId]?.schedules?.get(scheduleId)
        if (schedule) {
            schedule.linkGroup = null
            clearOrphanedLinkGroups()
        }
        state.remove("unlinkSchedule")
    }

    // Type/Capability
    if (state.setCapabilityShade) {
        def deviceId = state.setCapabilityShade
        restoreSettingsAfterCustom(deviceId)
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Shade")
        state.devices[deviceId].capability = "Shade"
        state.devices[deviceId].schedules.each { _, sched ->
            if (!sched.containsKey('skipComparison') || sched.skipComparison == null || sched.skipComparison == "-") {
                sched.skipComparison = "select"
            }
        }
        state.remove("setCapabilityShade")
    }

    if (state.setCapabilityDimmer) {
        def deviceId = state.setCapabilityDimmer
        restoreSettingsAfterCustom(deviceId)
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Dimmer")
        state.devices[deviceId].capability = "Dimmer"
        state.devices[deviceId].schedules.each { _, sched ->
            if (!sched.containsKey('skipComparison') || sched.skipComparison == null || sched.skipComparison == "-") {
                sched.skipComparison = "select"
            }
        }
        state.remove("setCapabilityDimmer")
    }

    if (state.setCapabilitySwitch) {
        def deviceId = state.setCapabilitySwitch
        restoreSettingsAfterCustom(deviceId)
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Switch")
        state.devices[deviceId].capability = "Switch"
        state.devices[deviceId].schedules.each { _, sched ->
            sched.skipComparison = "-"
        }
        state.remove("setCapabilitySwitch")
    }

    if (state.setCapabilityButton) {
        def deviceId = state.setCapabilityButton
        restoreSettingsAfterCustom(deviceId)
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Button")
        state.devices[deviceId].capability = "Button"
        state.devices[deviceId].schedules.each { _, sched ->
            sched.skipComparison = "-"
        }
        state.remove("setCapabilityButton")
    }

    if (state.setCapabilityLock) {
        def deviceId = state.setCapabilityLock
        restoreSettingsAfterCustom(deviceId)
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Lock")
        state.devices[deviceId].capability = "Lock"
        state.devices[deviceId].schedules.each { _, sched ->
            sched.skipComparison = "-"
        }
        state.remove("setCapabilityLock")
    }

    if (state.setCapabilityDoor) {
        def deviceId = state.setCapabilityDoor
        restoreSettingsAfterCustom(deviceId)
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Door")
        state.devices[deviceId].capability = "Door"
        state.devices[deviceId].schedules.each { _, sched ->
            sched.skipComparison = "-"
        }
        state.remove("setCapabilityDoor")
    }

    if (state.setCapabilityCustom) {
        def deviceId = state.setCapabilityCustom
        boolean changed = state.devices[deviceId].capability != "Custom"
        unlinkDeviceSchedulesForCapabilityChange(deviceId, "Custom")
        state.devices[deviceId].capability = "Custom"
        state.devices[deviceId].schedules.each { _, sched ->
            sched.skipComparison = "-"
            if (changed) {
                // Custom commands default to not restoring. Keep the previous choice so it comes back if the
                // device leaves Custom (the type link cycles through Custom, e.g. Switch -> Custom -> Dimmer).
                sched.restoreBeforeCustom = sched.restore
                sched.restore = false
            }
        }
        state.remove("setCapabilityCustom")
    }

    // Desired State
    if (state.desiredState) {
        def (deviceId, scheduleId) = state.desiredState.tokenize('|')
        touchedSchedules << [deviceId, scheduleId]
        logDebug "$deviceId|$scheduleId; ${state.devices[deviceId].schedules[scheduleId]}"
        if (state.devices[deviceId].schedules[scheduleId].desiredState == "on") {
            state.devices[deviceId].schedules[scheduleId].desiredState = "off"
        } else {
            state.devices[deviceId].schedules[scheduleId].desiredState = "on"
        }
        state.remove("desiredState")
    }

    // Sync any linked schedules that were touched above so their siblings stay identical
    touchedSchedules.unique().each { pair ->
        syncLinkedSchedules(pair[0], pair[1])
    }

    // Configure table
    String tableMarkup = renderScheduleTableMarkup()
    return loadCSS() + loadScript() + "<div id='schedule-table-wrapper'>" + tableMarkup + "</div>"
}

String renderScheduleTableMarkup() {
    // Also cleans up singleton groups left behind by versions before orphan
    // handling was added.
    clearOrphanedLinkGroups()

    // Give each persisted linkGroup a compact label for this table render. Deriving
    // labels from the stored device/schedule order keeps them steady when a time edit
    // re-sorts table rows, without adding state that needs migration or cleanup.
    Map<String, String> linkGroupLabels = [:]
    Map<String, Integer> linkGroupCounts = [:]
    int nextLinkGroupIndex = 0
    state.devices.each { groupDeviceId, deviceConfig ->
        deviceConfig.schedules?.each { groupScheduleId, schedule ->
            if (schedule?.linkGroup) {
                String linkGroup = schedule.linkGroup.toString()
                if (!linkGroupLabels.containsKey(linkGroup)) {
                    linkGroupLabels[linkGroup] = getLinkGroupDisplayLabel(nextLinkGroupIndex++)
                }
                linkGroupCounts[linkGroup] = (linkGroupCounts[linkGroup] ?: 0) + 1
            }
        }
    }

    // Configure table
    String str = """
        <div style='overflow-x:auto'><table class='mdl-data-table'>
        <thead><tr><th>#</th>
        <th>Device</th>
        <th>Current<br>State</th>
        <th>Type</th>
        <th class='prominent-border-right'>Add<br>Run</th>
        <th style='width: 60px !important'>Run<br>Time</th>
        <th>Use Hub<br>Variable?</th>
        <th>Use Sun<br>Set/Rise?</th>
        <th>Rise or<br>Set?</th>
        <th>Offset<br>+/-Min</th>
    """

    if (dualTimeBool) {
        str += "<th>Earlier<br>or Later</th>"
    }

    str += """
        <th>Sun</th>
        <th>Mon</th>
        <th>Tue</th>
        <th>Wed</th>
        <th>Thu</th>
        <th>Fri</th>
        <th>Sat</th>
        <th>Pause<br>Schedule</th>
        <th>Desired<br>State/Action</th>
"""
    if (onlyRunWhenNotAlreadySetBool) {
        str += "<th title='Dimmer brightness or shade open percentage (0=off/closed, 100=full/open)'>Brightness /<br>Open %</th><th class='prominent-border-right'>Don't Run<br>If Value Is</th>"
    } else {
        str += "<th class='prominent-border-right' title='Dimmer brightness or shade open percentage (0=off/closed, 100=full/open)'>Brightness /<br>Open %</th>"
    }

    str += """
        <th>Remove<br>Run</th>
        <th title='Copy or link this schedule to other devices of the same type'>Copy /<br>Link</th>
    """

    if (restoreAfterBootBool || restoreAfterModeChangeBool) {
        str += "<th>Restore</th>"
    }

    str += """
        </tr></thead>
    """

    def buildCellAttr = { boolean highlight, boolean includeRightBorder, boolean includeBottomBorder ->
        List<String> classes = []
        if (highlight) {
            classes << "group-highlight"
        }
        if (includeBottomBorder) {
            classes << "prominent-border-bottom"
        }
        if (includeRightBorder) {
            classes << "prominent-border-right"
        }
        classes ? "class='${classes.join(' ')}'" : ""
    }

    int zone = 0
    List tableDevices = getSelectedDevices()
    tableDevices.sort { it.displayName.toLowerCase() }.each { dev ->
        zone += 1

        //**** Setup 'Device' Section of Table ****//

        String deviceLink = "<a href='/device/edit/$dev.id' target='_blank' title='Open Device Page for $dev'>$dev</a>"
        String addNewRunButton = buttonLink("addNew|$dev.id", "<iconify-icon icon='material-symbols:add-circle-outline-rounded'></iconify-icon>", "#4CAF50", "24px")
        int thisZone = state.devices["$dev.id"].zone = zone
        def deviceSchedules = state.devices["$dev.id"].schedules

        deviceSchedules.each { entry ->
            if (!entry.value.earlierLater) {
                entry.value.earlierLater = "select"
            } else {
                entry.value.earlierLater = entry.value.earlierLater.toString().toLowerCase()
            }
            if (!entry.value.containsKey('skipComparison') || entry.value.skipComparison == null) {
                entry.value.skipComparison = (state.devices["$dev.id"].capability in ["Dimmer", "Shade"]) ? "select" : "-"
            } else if (state.devices["$dev.id"].capability in ["Dimmer", "Shade"] && entry.value.skipComparison == "-") {
                entry.value.skipComparison = "select"
            } else if (!(state.devices["$dev.id"].capability in ["Dimmer", "Shade"])) {
                entry.value.skipComparison = "-"
            }
            ensureSecondaryTimeConfig(entry.value)
        }

        int scheduleCount = deviceSchedules.collect { entry ->
            (dualTimeBool && ["earlier", "later"].contains(entry.value.earlierLater)) ? 2 : 1
        }.sum()

        if (scheduleCount == 0) {
            scheduleCount = 1
        }

        List<String> spanCellClasses = ["no-group-highlight"]
        if (zone != tableDevices.size()) {
            spanCellClasses << "prominent-border-bottom"
        }
        String spanClassAttr = "class='${spanCellClasses.join(' ')}'"

        List<String> deviceCellClasses = ["device-link", "no-group-highlight"]
        if (zone != tableDevices.size()) {
            deviceCellClasses << "prominent-border-bottom"
        }
        String deviceCellClassAttr = "class='${deviceCellClasses.join(' ')}'"

        List<String> addNewCellClasses = ["no-group-highlight", "prominent-border-right"]
        if (zone != tableDevices.size()) {
            addNewCellClasses << "prominent-border-bottom"
        }
        String addNewClassAttr = "class='${addNewCellClasses.join(' ')}'"

        String zoneCell = "<td ${spanClassAttr} rowspan='$scheduleCount'>$thisZone</td>"
        String deviceCell = "<td ${deviceCellClassAttr} rowspan='$scheduleCount'>$deviceLink</td>"

        String statusCell
        def deviceCapability = state.devices["$dev.id"]?.capability

        // Render status icon based on selected capability, not device capabilities
        if (deviceCapability == "Lock") {
            def currentLock = dev.currentValue("lock")
            String lockTitle = currentLock ? "Device is currently ${currentLock}" : "Lock device"
            String lockIcon = currentLock == "locked" ? "lock" : "lock-open"
            String lockColor = currentLock == "locked" ? "#4CAF50" : "#F44336"
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='${lockTitle}' style='color:${lockColor};font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:${lockIcon}'></iconify-icon></span>" +
                          "</td>"
        } else if (deviceCapability == "Door") {
            def currentDoor = dev.currentValue("door")
            String doorTitle = currentDoor ? "Device is currently ${currentDoor}" : "Garage door/gate device"
            String doorIcon = currentDoor == "open" ? "garage-home" : "garage"
            String doorColor = currentDoor == "open" ? "#F44336" : "#4CAF50"
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='${doorTitle}' style='color:${doorColor};font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:${doorIcon}'></iconify-icon></span>" +
                          "</td>"
        } else if (deviceCapability == "Button") {
            // Button device status - buttons don't have on/off state, show neutral icon
            String buttonTitle = "Button device"
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='${buttonTitle}' style='color:#2196F3;font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:radio-button-checked'></iconify-icon></span>" +
                          "</td>"
        } else if (deviceCapability == "Shade") {
            def currentPosition = dev.currentValue("position")
            def currentShadeState = dev.currentValue("windowShade")
            String positionDisplay = currentPosition != null ? "<span style='display:block;font-size:12px;font-weight:normal;margin-top:2px'>${currentPosition}%</span>" : ""
            String shadeStateText = currentShadeState ?: "unknown"
            String shadeIcon = shadeStateText == "closed" ? "blinds-closed" : "blinds"
            String shadeColor = shadeStateText == "closed" ? "#757575" : "#2196F3"
            String shadeTitle = currentPosition != null ? "Shade is ${shadeStateText} at ${currentPosition}%" : "Shade is ${shadeStateText}"
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='${shadeTitle}' style='color:${shadeColor};font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:${shadeIcon}'></iconify-icon></span>" +
                          positionDisplay +
                          "</td>"
        } else if (deviceCapability == "Dimmer") {
            String levelDisplay = ""
            String levelTitleSuffix = ""
            def currentLevel = dev.currentValue("level")
            if (currentLevel != null) {
                String currentLevelPercent = "${currentLevel}%"
                levelDisplay = "<span style='display:block;font-size:12px;font-weight:normal;margin-top:2px'>${currentLevelPercent}</span>"
                levelTitleSuffix = " at ${currentLevelPercent}"
            }
            String switchColor = dev.currentSwitch == 'on' ? '#4CAF50' : '#F44336'
            String switchIcon = dev.currentSwitch == 'on' ? 'lightbulb' : 'lightbulb-outline'
            String switchTitle = "Device is currently ${dev.currentSwitch ?: 'unknown'}${levelTitleSuffix}"
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='${switchTitle}' style='color:${switchColor};font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:${switchIcon}'></iconify-icon></span>" +
                          levelDisplay +
                          "</td>"
        } else if (deviceCapability == "Switch") {
            String switchColor = dev.currentSwitch == 'on' ? '#4CAF50' : '#F44336'
            String switchIcon = dev.currentSwitch == 'on' ? 'toggle-on' : 'toggle-off'
            String switchTitle = "Device is currently ${dev.currentSwitch ?: 'unknown'}"
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='${switchTitle}' style='color:${switchColor};font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:${switchIcon}'></iconify-icon></span>" +
                          "</td>"
        } else if (deviceCapability == "Custom") {
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='Custom command device' style='color:var(--sm-custom, #7E57C2);font-weight:bold;text-align:center'>" +
                          "<span style='display:block;font-size:24px'><iconify-icon icon='material-symbols:terminal'></iconify-icon></span>" +
                          "</td>"
        } else {
            statusCell = "<td ${spanClassAttr} rowspan='$scheduleCount'></td>"
        }

        def supportedCapabilities = []
        if (dev.capabilities.find { it.name == "WindowShade" }) {
            supportedCapabilities.add("Shade")
        }
        if (dev.capabilities.find { it.name == "SwitchLevel" }) {
            supportedCapabilities.add("Dimmer")
        }
        if (dev.capabilities.find { it.name == "Switch" }) {
            supportedCapabilities.add("Switch")
        }
        if (dev.capabilities.find { it.name in ["PushableButton", "HoldableButton", "DoubleTapableButton", "ReleasableButton"] }) {
            supportedCapabilities.add("Button")
        }
        if (dev.capabilities.find { it.name == "Lock" }) {
            supportedCapabilities.add("Lock")
        }
        if (dev.capabilities.find { it.name == "GarageDoorControl" }) {
            supportedCapabilities.add("Door")
        }
        // Every device has commands, so any device can be switched to the Custom type
        supportedCapabilities.add("Custom")

        String capabilityCell
        if (supportedCapabilities.size() > 1) {
            int nextIndex = (supportedCapabilities.indexOf(state.devices["$dev.id"].capability) + 1) % supportedCapabilities.size()
            def capabilityButton = buttonLink("setCapability${supportedCapabilities[nextIndex]}|${dev.id}", state.devices[dev.id].capability, "#2196F3")
            capabilityCell = "<td ${spanClassAttr} rowspan='$scheduleCount' style='font-weight:bold' title='Capability: ${state.devices["$dev.id"].capability}'>$capabilityButton</td>"
        } else {
            capabilityCell = "<td ${spanClassAttr} rowspan='$scheduleCount' title='Capability: ${state.devices["$dev.id"].capability}'>${state.devices["$dev.id"].capability}</td>"
        }

        String addNewCell = "<td ${addNewClassAttr} rowspan='$scheduleCount' title='Click to add new time for this device'>$addNewRunButton</td>"

        //**** Update sunrise/set & hub variable times ****//
        refreshVariables()

        // order schedules so table is sorted by time (using the effective run time)
        Map<String, Long> sortKeyCache = [:]
        Closure<Long> resolveSortKey = { entry ->
            if (!sortKeyCache.containsKey(entry.key)) {
                sortKeyCache[entry.key] = buildScheduleSortKey(entry.value)
            }
            return sortKeyCache[entry.key]
        }

        def sortedSchedules = deviceSchedules.sort { a, b ->
            Long keyA = resolveSortKey(a)
            Long keyB = resolveSortKey(b)
            int comparison = keyA <=> keyB
            if (comparison != 0) {
                return comparison
            }
            return a.key <=> b.key
        }

        int rowsRemaining = scheduleCount
        boolean firstScheduleRow = true

        sortedSchedules.each { scheduleId, schedule ->
            String deviceAndScheduleId = "${dev.id}|$scheduleId"
            boolean hasSecondaryRow = dualTimeBool && ["earlier", "later"].contains(schedule.earlierLater)
            boolean showRunIndicator = hasSecondaryRow
            boolean runsAtSecondary = false
            if (showRunIndicator) {
                def effectiveInfo = getEffectiveTimeConfig(schedule)
                runsAtSecondary = effectiveInfo?.isSecondary ?: false
            }
            boolean isLastRowAfterThis = (!hasSecondaryRow && rowsRemaining == 1)
            boolean addBottomBorder = (isLastRowAfterThis && zone != tableDevices.size())
            String tdAttr = buildCellAttr(hasSecondaryRow, false, addBottomBorder)
            String tdAttrRight = buildCellAttr(hasSecondaryRow, true, addBottomBorder)

            String thisStartTime = getTimeFromDateTimeString(schedule.startTime)
            String thisOffsetTime = (schedule.offset != null) ? schedule.offset.toString() : "0"

            List<String> rowClasses = ["device-section"]
            if (hasSecondaryRow) {
                rowClasses << "schedule-group-primary"
            }
            String rowClassAttr = rowClasses ? " class='${rowClasses.join(' ')}'" : ""
            str += "<tr${rowClassAttr}>"

            if (firstScheduleRow) {
                str += zoneCell + deviceCell + statusCell + capabilityCell + addNewCell
            }

            String startTime
            if (schedule.sunTime) {
                startTime = formatTimeAmPm(thisStartTime)
            } else if (schedule.useVariableTime) {
                if (schedule.variableTime) {
                    def variableValue = getValueForHubVariable(schedule.variableTime)
                    if (variableValue == null) {
                        startTime = buttonLink("selectVariableStartTime|$deviceAndScheduleId", "Select Variable", "var(--sm-level, MediumBlue)")
                    } else {
                        startTime = buttonLink("selectVariableStartTime|$deviceAndScheduleId", formatHubVariableNameWithTime(schedule.variableTime, schedule.startTime), "var(--sm-level, MediumBlue)")
                    }
                } else {
                    startTime = buttonLink("selectVariableStartTime|$deviceAndScheduleId", "Select<br>Variable", "var(--sm-level, MediumBlue)")
                }
            } else {
                startTime = buttonLink("editStartTime|$deviceAndScheduleId", thisStartTime, "var(--sm-level, MediumBlue)", "15px", formatTimeAmPm(thisStartTime))
            }

            if (hasSecondaryRow) {
                String primaryBadgeClass = runsAtSecondary ? "schedule-badge" : "schedule-badge schedule-badge-active"
                String primaryIndicator = (!runsAtSecondary && showRunIndicator) ? "<span class='schedule-run-indicator' title='Schedule will run at this time'><iconify-icon icon='material-symbols:schedule-rounded'></iconify-icon>Runs At</span>" : ""
                startTime = "<div class='schedule-time-wrapper'><span class='${primaryBadgeClass}'>Time 1</span>${primaryIndicator}${startTime}</div>"
            }

            String sunCheckBoxT = (schedule.sun) ? buttonLink("sunUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("sunChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String monCheckBoxT = (schedule.mon) ? buttonLink("monUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("monChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String tueCheckBoxT = (schedule.tue) ? buttonLink("tueUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("tueChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String wedCheckBoxT = (schedule.wed) ? buttonLink("wedUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("wedChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String thuCheckBoxT = (schedule.thu) ? buttonLink("thuUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("thuChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String friCheckBoxT = (schedule.fri) ? buttonLink("friUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("friChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String satCheckBoxT = (schedule.sat) ? buttonLink("satUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("satChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String pauseCheckBoxT = (schedule.pause) ? buttonLink("pauseUnChecked|$deviceAndScheduleId", "<iconify-icon icon=ic:sharp-pause-circle-filled></iconify-icon>", "red", "23px") : buttonLink("pauseChecked|$deviceAndScheduleId", "<iconify-icon icon=ic:baseline-play-circle></iconify-icon>", "green", "23px")
            String useVariableTimeCheckBoxT = (schedule.useVariableTime) ? buttonLink("useVariableTimeUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "var(--sm-purple, purple)", "23px") : buttonLink("useVariableTimeChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String sunTimeCheckBoxT = (schedule.sunTime) ? buttonLink("sunTimeUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "var(--sm-purple, purple)", "23px") : buttonLink("sunTimeChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
            String sunsetCheckBoxT = (schedule.sunset) ? buttonLink("sunsetUnChecked|$deviceAndScheduleId", "<iconify-icon icon=ph:moon-stars-duotone></iconify-icon>", "DodgerBlue", "23px") : buttonLink("sunsetChecked|$deviceAndScheduleId", "<iconify-icon icon='ph:sun-duotone'></iconify-icon>", "orange", "23px")
            String offset = buttonLink("newOffset|$deviceAndScheduleId", thisOffsetTime, "var(--sm-level, MediumBlue)")
            String removeRunButton = buttonLink("removeRunTime|$deviceAndScheduleId", "x", "red", "23px")
            // linkText is kept plain (no quotes) since it's embedded inside the onclick JS argument;
            // the icon markup itself is passed as displayText so it only appears in the visible label.
            String copyScheduleButton = buttonLink("copySchedule|$deviceAndScheduleId", "Copy", "var(--sm-level, MediumBlue)", "20px", "<iconify-icon icon='material-symbols:content-copy'></iconify-icon>")
            String copyToCellContent = copyScheduleButton
            String copyToCellTitle = "Copy this schedule to other devices of the same type"
            if (schedule.linkGroup) {
                String linkGroup = schedule.linkGroup.toString()
                String groupLabel = linkGroupLabels[linkGroup]
                int linkedScheduleCount = linkGroupCounts[linkGroup] ?: 0
                String groupBadge = "<span class='link-group-badge' role='button' tabindex='0' title='View the ${linkedScheduleCount} schedules in linked group ${groupLabel}' onclick=\"linkedScheduleGroupPopup('${dev.id}','${scheduleId}','${groupLabel}')\" onkeydown=\"if(event.key==='Enter'||event.key===' '){event.preventDefault();linkedScheduleGroupPopup('${dev.id}','${scheduleId}','${groupLabel}')}\">${groupLabel}</span>"
                String unlinkButton = buttonLink("unlinkSchedule|$deviceAndScheduleId", "Unlink", "#4CAF50", "20px", "<iconify-icon icon='material-symbols:link-off'></iconify-icon>")
                copyToCellContent = "<div class='link-controls'>$groupBadge $unlinkButton $copyScheduleButton</div>"
                copyToCellTitle = "Linked group ${groupLabel} (${linkedScheduleCount} schedules). Click the ${groupLabel} badge to see its members, or the chain icon to unlink just this device."
            }
            String desiredStateButton = buttonLink("desiredState|$deviceAndScheduleId", schedule.desiredState, "${schedule.desiredState == "on" ? "green" : "red"}", "15px; font-weight:bold")
            String desiredLevelButton = buttonLink("desiredLevel|$deviceAndScheduleId|${deviceCapability}", schedule.desiredLevel.toString(), "var(--sm-level, MediumBlue)")

            // Handle button device specifics
            if (state.devices["$dev.id"].capability == "Button") {
                ensureButtonScheduleDefaults(schedule, dev)

                // For button devices, show button config instead of desired state
                def buttonCount = dev.currentValue("numberOfButtons") ?: 1
                def buttonNum = schedule.buttonNumber ?: 1
                def actions = getSupportedButtonActions(dev)
                def actionVal = schedule.buttonAction ?: (actions ? actions[0] : "No commands found")

                // Action and button number are edited in a popup; the cell shows the current choice.
                // Actions come from a fixed list (doubleTap/hold/push/release), so they are safe in the onclick.
                String buttonLabel = actions ? "${actionVal}<br>button ${buttonNum}" : "No commands found"
                desiredStateButton = popupCell("buttonConfig|${deviceAndScheduleId}", """buttonConfigPopup("${dev.id}","${scheduleId}","${actionVal}",${buttonNum},"${actions.join(',')}",${buttonCount})""", buttonLabel)
                desiredLevelButton = ""
            } else if (state.devices["$dev.id"].capability == "Lock") {
                // For lock devices, lock/unlock is chosen in a popup
                def lockAction = schedule.lockAction ?: "lock"
                desiredStateButton = popupCell("lockAction|${deviceAndScheduleId}", """actionChoicePopup("${dev.id}","${scheduleId}","lock","${lockAction}")""", lockAction)
                desiredLevelButton = ""
            } else if (state.devices["$dev.id"].capability == "Door") {
                // For garage door/gate devices, open/close is chosen in a popup
                def doorAction = schedule.doorAction ?: "close"
                desiredStateButton = popupCell("doorAction|${deviceAndScheduleId}", """actionChoicePopup("${dev.id}","${scheduleId}","door","${doorAction}")""", doorAction)
                desiredLevelButton = ""
            } else if (state.devices["$dev.id"].capability == "Custom") {
                // Custom devices run a chosen command (with parameters) instead of on/off
                String commandText = formatCustomCommand(schedule, dev)
                String commandLabel = commandText ? "<span style='font-family:monospace;font-size:13px;word-break:break-all'>${escapeHtmlText(commandText)}</span>" : "Select Command"
                desiredStateButton = buttonLink("customCommand|$deviceAndScheduleId", "Custom", commandText ? "var(--sm-custom, #7E57C2)" : "var(--sm-help, #757575)", "15px", commandLabel)
                desiredLevelButton = ""
            } else if (state.devices["$dev.id"].capability == "Shade") {
                // Shades use a direct 0-100 position instead of on/off state.
                desiredStateButton = "<span style='color:#2196F3;font-weight:bold'>Position</span>"
                desiredLevelButton = buttonLink("desiredLevel|$deviceAndScheduleId|Shade", schedule.desiredLevel.toString(), "var(--sm-level, MediumBlue)")
            } else {
                desiredStateButton = buttonLink("desiredState|$deviceAndScheduleId", schedule.desiredState, "${schedule.desiredState == "on" ? "green" : "red"}", "15px; font-weight:bold")
                desiredLevelButton = buttonLink("desiredLevel|$deviceAndScheduleId|${deviceCapability}", schedule.desiredLevel.toString(), "var(--sm-level, MediumBlue)")
            }

            String skipComparisonButton = "-"
            if (onlyRunWhenNotAlreadySetBool) {
                if (state.devices["$dev.id"].capability in ["Dimmer", "Shade"]) {
                    String comparison = (schedule.skipComparison ?: "select").toString().toLowerCase()
                    if (comparison == "-") {
                        comparison = "select"
                    }
                    if (!["select", "greater", "less"].contains(comparison)) {
                        comparison = "select"
                    }
                    schedule.skipComparison = comparison
                    String skipLabel
                    String skipColor
                    switch (comparison) {
                        case "greater":
                            skipLabel = "Greater"
                            skipColor = "#1E88E5"
                            break
                        case "less":
                            skipLabel = "Less"
                            skipColor = "#1E88E5"
                            break
                        default:
                            skipLabel = "Select"
                            skipColor = "#757575"
                            break
                    }
                    skipComparisonButton = buttonLink("toggleSkipComparison|$deviceAndScheduleId", skipLabel, skipColor)
                } else {
                    schedule.skipComparison = "-"
                }
            }

            if (schedule.sunTime) {
                str += "<td ${tdAttr} id='editStartTime|${deviceAndScheduleId}' title='Start Time with Sunset or Sunrise +/- offset'>$startTime</td>" +
                        "<td ${tdAttr}>Using Sun<br>Time</td>"
            } else if (schedule.useVariableTime){
                str += "<td ${tdAttr} title='Select Hub Variable'>$startTime</td>" +
                        "<td ${tdAttr} title='Use a hub variable'>$useVariableTimeCheckBoxT</td>"
            } else {
                str += "<td ${tdAttr} style='font-weight:bold !important' title='${thisStartTime ? "Click to Change Start Time" : "Select"}'>$startTime</td>" +
                        "<td ${tdAttr} title='Use a hub variable'>$useVariableTimeCheckBoxT</td>"
            }

            if (schedule.useVariableTime) {
                str += "<td ${tdAttr} colspan=2 title='Variable selected time (not sunset/sunrise)'>Hub Variable</td>" +
                       "<td ${tdAttr} style='font-weight:bold' title='${thisOffsetTime ? "Click to set +/- minutes for Sunset or Sunrise start time" : "Select"}'>$offset</td>"
            } else {
                str += "<td ${tdAttr} title='Use Sunrise or Sunset for Start time'>$sunTimeCheckBoxT</td>"
                if (schedule.sunTime) {
                str += "<td ${tdAttr} title='Sunset start (moon), otherwise Sunrise start(sun)'>$sunsetCheckBoxT</td>" +
                            "<td ${tdAttr} style='font-weight:bold' title='${thisOffsetTime ? "Click to set +/- minutes for Sunset or Sunrise start time" : "Select"}'>$offset</td>"
                } else {
                str += "<td ${tdAttr} colspan=2 title='User Entered time (not sunset/sunrise)'>User Time</td>"
                }
            }

            if (dualTimeBool) {
                String selectionValue = (schedule.earlierLater ?: "select").toString().toLowerCase()
                String displayText = selectionValue.capitalize()
                String toggleColor = selectionValue == "select" ? "#757575" : "#2196F3"
                String earlierLaterButton = buttonLink("toggleEarlierLater|$deviceAndScheduleId", displayText, toggleColor)
                str += "<td ${tdAttr} title='Choose which configured time should run'>$earlierLaterButton</td>"
            }

             String desiredStateTitle = state.devices["$dev.id"].capability == "Button" ? "Button Configuration" :
                                        (state.devices["$dev.id"].capability == "Shade" ? "Shade position is controlled by the Position column" :
                                        (state.devices["$dev.id"].capability == "Custom" ? "Click to choose the command to run" : "Click to change desired state"))
             str += "<td ${tdAttr} title='Check Box to select Day'>$sunCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to select Day'>$monCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to select Day'>$tueCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to select Day'>$wedCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to select Day'>$thuCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to select Day'>$friCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to select Day'>$satCheckBoxT</td>" +
                    "<td ${tdAttr} title='Check Box to Pause this device schedule, Red is paused, Green is run'>$pauseCheckBoxT</td>" +
                    "<td ${tdAttr} title='${desiredStateTitle}'>$desiredStateButton</td>"

            boolean isShade = state.devices["$dev.id"].capability == "Shade"
            boolean showDesiredLevel = isShade || !(state.devices["$dev.id"].capability in ["Switch", "Button", "Custom"] || (schedule.desiredState && schedule.desiredState == "off"))
            if (showDesiredLevel) {
                String levelTitle = isShade ? "Click to set shade position (0=closed, 100=open)" : "Click to set dimmer level"
                str += "<td ${onlyRunWhenNotAlreadySetBool ? tdAttr : tdAttrRight} style='font-weight:bold' title='${levelTitle}'>$desiredLevelButton</td>"
            } else {
                if (!(state.devices["$dev.id"].capability in ["Dimmer", "Shade"])) {
                    schedule.skipComparison = "-"
                }
                str += "<td ${onlyRunWhenNotAlreadySetBool ? tdAttr : tdAttrRight}>-</td>"
            }

            if (onlyRunWhenNotAlreadySetBool) {
                if (showDesiredLevel) {
                    str += "<td ${tdAttrRight} title='Skip when current level already meets criteria'>$skipComparisonButton</td>"
                } else {
                    str += "<td ${tdAttrRight}>-</td>"
                }
            }

            str += "<td ${tdAttr} title='Click to remove run'>$removeRunButton</td>"
            str += "<td ${tdAttr} title='${copyToCellTitle}'>$copyToCellContent</td>"

            if (restoreAfterBootBool || restoreAfterModeChangeBool) {
                if (schedule.restore == null) {
                    schedule.restore = true // Default to true if not set
                }

                def restoreToggle = (schedule.restore) ? buttonLink("restoreToggle|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "green", "23px") : buttonLink("restoreToggle|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
                str += "<td ${tdAttr} title='Restore this schedule at boot/mode change'>$restoreToggle</td>"
            }

            str += "</tr>"
            rowsRemaining -= 1
            firstScheduleRow = false

            if (hasSecondaryRow) {
                def secondary = ensureSecondaryTimeConfig(schedule)
                boolean secondaryIsLast = (rowsRemaining == 1)
                boolean secondaryBottomBorder = (secondaryIsLast && zone != tableDevices.size())
                String secondaryAttr = buildCellAttr(true, false, secondaryBottomBorder)
                String secondaryRightAttr = buildCellAttr(true, true, secondaryBottomBorder)

                String secondaryStartTime = getTimeFromDateTimeString(secondary.startTime)
                String secondaryOffsetValue = (secondary.offset != null) ? secondary.offset.toString() : "0"

                String secondaryUseVariableButton = (secondary.useVariableTime) ? buttonLink("useVariableTimeSecondaryUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "var(--sm-purple, purple)", "23px") : buttonLink("useVariableTimeSecondaryChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
                String secondarySunTimeButton = (secondary.sunTime) ? buttonLink("sunTimeSecondaryUnChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box'></iconify-icon>", "var(--sm-purple, purple)", "23px") : buttonLink("sunTimeSecondaryChecked|$deviceAndScheduleId", "<iconify-icon icon='material-symbols:check-box-outline-blank'></iconify-icon>", "var(--sm-unchecked, black)", "23px")
                String secondarySunsetButton = (secondary.sunset) ? buttonLink("sunsetSecondaryUnChecked|$deviceAndScheduleId", "<iconify-icon icon=ph:moon-stars-duotone></iconify-icon>", "DodgerBlue", "23px") : buttonLink("sunsetSecondaryChecked|$deviceAndScheduleId", "<iconify-icon icon='ph:sun-duotone'></iconify-icon>", "orange", "23px")
                String secondaryOffsetButton = buttonLink("newOffset|$deviceAndScheduleId|secondary", secondaryOffsetValue, "var(--sm-level, MediumBlue)")

                String secondaryStartDisplay
                if (secondary.sunTime) {
                    secondaryStartDisplay = formatTimeAmPm(secondaryStartTime)
                } else if (secondary.useVariableTime) {
                    if (secondary.variableTime) {
                        def variableValue = getValueForHubVariable(secondary.variableTime)
                        if (variableValue == null) {
                            secondaryStartDisplay = buttonLink("selectVariableStartTime|$deviceAndScheduleId|secondary", "Select Variable", "var(--sm-level, MediumBlue)")
                        } else {
                            secondaryStartDisplay = buttonLink("selectVariableStartTime|$deviceAndScheduleId|secondary", formatHubVariableNameWithTime(secondary.variableTime, secondary.startTime), "var(--sm-level, MediumBlue)")
                        }
                    } else {
                        secondaryStartDisplay = buttonLink("selectVariableStartTime|$deviceAndScheduleId|secondary", "Select<br>Variable", "var(--sm-level, MediumBlue)")
                    }
                } else {
                    secondaryStartDisplay = buttonLink("editStartTime|$deviceAndScheduleId|secondary", secondaryStartTime, "var(--sm-level, MediumBlue)", "15px", formatTimeAmPm(secondaryStartTime))
                }

                String secondaryBadgeClass = runsAtSecondary ? "schedule-badge schedule-badge-secondary schedule-badge-active" : "schedule-badge schedule-badge-secondary"
                String secondaryIndicator = (runsAtSecondary && showRunIndicator) ? "<span class='schedule-run-indicator' title='Schedule will run at this time'><iconify-icon icon='material-symbols:schedule-rounded'></iconify-icon>Runs At</span>" : ""
                secondaryStartDisplay = "<div class='schedule-time-wrapper'><span class='${secondaryBadgeClass}'>Time 2</span>${secondaryIndicator}${secondaryStartDisplay}</div>"

                str += "<tr class='device-section schedule-group-secondary'>"
                if (secondary.sunTime) {
                    str += "<td ${secondaryAttr} id='editStartTime|${deviceAndScheduleId}|secondary' title='Start Time with Sunset or Sunrise +/- offset'>$secondaryStartDisplay</td>" +
                           "<td ${secondaryAttr}>Using Sun<br>Time</td>"
                } else if (secondary.useVariableTime) {
                    str += "<td ${secondaryAttr} title='Select Hub Variable'>$secondaryStartDisplay</td>" +
                           "<td ${secondaryAttr} title='Use a hub variable'>$secondaryUseVariableButton</td>"
                } else {
                    str += "<td ${secondaryAttr} style='font-weight:bold !important' title='${secondaryStartTime ? "Click to Change Start Time" : "Select"}'>$secondaryStartDisplay</td>" +
                           "<td ${secondaryAttr} title='Use a hub variable'>$secondaryUseVariableButton</td>"
                }

                if (secondary.useVariableTime) {
                    str += "<td ${secondaryAttr} colspan=2 title='Variable selected time (not sunset/sunrise)'>Hub Variable</td>" +
                           "<td ${secondaryAttr} style='font-weight:bold' title='${secondaryOffsetValue ? "Click to set +/- minutes for Sunset or Sunrise start time" : "Select"}'>$secondaryOffsetButton</td>"
                } else {
                    str += "<td ${secondaryAttr} title='Use Sunrise or Sunset for Start time'>$secondarySunTimeButton</td>"
                    if (secondary.sunTime) {
                        str += "<td ${secondaryAttr} title='Sunset start (moon), otherwise Sunrise start(sun)'>$secondarySunsetButton</td>" +
                               "<td ${secondaryAttr} style='font-weight:bold' title='${secondaryOffsetValue ? "Click to set +/- minutes for Sunset or Sunrise start time" : "Select"}'>$secondaryOffsetButton</td>"
                    } else {
                        str += "<td ${secondaryAttr} colspan=2 title='User Entered time (not sunset/sunrise)'>User Time</td>"
                    }
                }

                if (dualTimeBool) {
                    str += "<td ${secondaryAttr}></td>"
                }

                // Blank out remaining columns for the secondary row
                7.times { str += "<td ${secondaryAttr}></td>" }
                str += "<td ${secondaryAttr}></td>" // Pause
                str += "<td ${secondaryAttr}></td>" // Desired state
                if (onlyRunWhenNotAlreadySetBool) {
                    str += "<td ${secondaryAttr}></td>" // Desired level
                    str += "<td ${secondaryRightAttr}></td>" // Skip column
                } else {
                    str += "<td ${secondaryRightAttr}></td>" // Desired level
                }
                str += "<td ${secondaryAttr}></td>" // Remove run
                str += "<td ${secondaryAttr}></td>" // Copy to

                if (restoreAfterBootBool || restoreAfterModeChangeBool) {
                    str += "<td ${secondaryAttr}></td>"
                }

                str += "</tr>"
                rowsRemaining -= 1
            }
        }
    }
    str += "</table></div>"
    return str
}

private String getLinkGroupDisplayLabel(int index) {
    String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    int value = index + 1
    String label = ""
    while (value > 0) {
        value--
        int characterIndex = value % 26
        label = alphabet.substring(characterIndex, characterIndex + 1) + label
        value = (int) (value / 26)
    }
    return label
}


//**** Handlers ****//

// Hubitat can briefly retain the enabled preference while its selected device is
// unavailable (for example while settings are being edited or after device removal).
// Treat that as a failed condition instead of dereferencing a null device.
private boolean activationSwitchConditionMet() {
    if (!switchActivationBool) return true

    if (!activationSwitch) {
        logWarn "Activation switch condition is enabled, but no activation switch is available"
        return false
    }
    if (!activationSwitchOnOff) {
        logWarn "Activation switch condition is enabled, but no required on/off state is selected"
        return false
    }

    String currentState = activationSwitch.currentValue("switch")?.toString()
    if (currentState == null) {
        logWarn "Activation switch ${activationSwitch} did not report a current switch state"
        return false
    }

    return currentState == activationSwitchOnOff.toString()
}

void switchHandler(data) {
    if (logEnableBool) logDebug "switchHandler - data: $data"

    // If this is set, crons should not even be scheduled but we'll check anyways
    if (pauseBool) {
        if (logEnableBool) logDebug "All schedules have been manually paused. Skipping."
        return
    }

    String deviceId = data?.deviceId?.toString()
    String scheduleId = data?.scheduleId?.toString()
    if (!deviceId || !scheduleId) {
        logWarn "Skipping scheduled run because its device or schedule ID is missing: $data"
        return
    }

    def deviceConfig = state.devices[deviceId]
    if (!deviceConfig) {
        logWarn "Skipping stale scheduled run because device configuration $deviceId no longer exists"
        return
    }

    def schedule = deviceConfig.schedules?.get(scheduleId)
    if (!schedule) {
        logWarn "Skipping stale scheduled run because schedule $scheduleId for device $deviceId no longer exists"
        return
    }

    def device = findSelectedDevice(deviceId)
    if (!device) {
        logWarn "Skipping scheduled run because device $deviceId is no longer selected or available"
        return
    }

    if ((modeBool && mode != null && mode.contains(location.mode)) || !modeBool || mode == null) {
        if (activationSwitchConditionMet()) {
            if (!schedule.pause) { // If schedule is paused it should never be scheduled anyway. We'll still check.
                // Check to make sure the date is correct if we're using Hub Variables
                def effectiveConfig = getEffectiveTimeConfig(schedule).config
                def validDate = true
                if (effectiveConfig.useVariableTime && effectiveConfig.variableTime != null) {
                    def dateStr = getDateFromDateTimeString(effectiveConfig.startTime)
                    if (!dateStr.equals("9999-99-99")){ // this indicates the Hub Variable is only a time, not datetime
                        def parsedDate = Date.parse('yyyy-MM-dd', dateStr).clearTime()
                        validDate = new Date().clearTime() == parsedDate
                    }
                }

                if (validDate) {
                    logDebug "switchHandler - Device: $device; schedule: $schedule"
                    boolean supportsLevelComparison = deviceConfig.capability in ["Dimmer", "Shade"]
                    boolean comparisonAppliesToAction = deviceConfig.capability == "Shade" || schedule.desiredState == "on"
                    if (onlyRunWhenNotAlreadySetBool && supportsLevelComparison && comparisonAppliesToAction) {
                        String comparison = (schedule.skipComparison ?: "select").toString().toLowerCase()
                        if (comparison == "-") {
                            comparison = "select"
                        }
                        if (["greater", "less"].contains(comparison)) {
                            Closure<Integer> toInt = { val ->
                                if (val == null) {
                                    return null
                                }
                                if (val instanceof Number) {
                                    return (val as Number).intValue()
                                }
                                try {
                                    return val.toString().toBigDecimal().intValue()
                                } catch (Exception ignored) {
                                    return null
                                }
                            }

                            String valueAttribute = deviceConfig.capability == "Shade" ? "position" : "level"
                            Integer currentValue = toInt(device?.currentValue(valueAttribute))
                            Integer desiredValue = toInt(schedule.desiredLevel)
                            String currentSwitch = deviceConfig.capability == "Dimmer" ? device?.currentValue("switch") : null

                            if (currentValue != null && desiredValue != null) {
                                boolean thresholdMatches = (comparison == "greater" && currentValue > desiredValue) ||
                                                           (comparison == "less" && currentValue < desiredValue)
                                boolean skipRun = deviceConfig.capability == "Shade" ? thresholdMatches :
                                                  (currentSwitch == "on" && thresholdMatches)
                                if (skipRun) {
                                    String valueName = deviceConfig.capability == "Shade" ? "position" : "level"
                                    logDebug "Skipping run for Device: $device; schedule: $schedule - current $valueName $currentValue ${comparison == 'greater' ? '>' : '<'} desired $valueName $desiredValue"
                                    return
                                }
                            }
                        }
                    }
                    if (deviceConfig.capability == "Button") {
                        ensureButtonScheduleDefaults(schedule, device)
                        String validationError = getButtonScheduleValidationError(schedule, device)
                        if (!validationError) {
                            device."$schedule.buttonAction"(schedule.buttonNumber)
                            logDebug "$device $schedule.buttonAction $schedule.buttonNumber triggered"
                        } else {
                            logError "Cannot run button schedule for $device: $validationError (action: ${schedule.buttonAction}, number: ${schedule.buttonNumber})"
                        }
                    } else if (deviceConfig.capability == "Lock") {
                        // Handle lock devices
                        def lockAction = schedule.lockAction ?: "lock"
                        if (lockAction == "lock") {
                            device.lock()
                            logDebug "$device locked"
                        } else if (lockAction == "unlock") {
                            device.unlock()
                            logDebug "$device unlocked"
                        }
                    } else if (deviceConfig.capability == "Door") {
                        // Handle garage door/gate devices
                        def doorAction = schedule.doorAction ?: "close"
                        if (doorAction == "open") {
                            device.open()
                            logDebug "$device opened"
                        } else if (doorAction == "close") {
                            device.close()
                            logDebug "$device closed"
                        }
                    } else if (deviceConfig.capability == "Custom") {
                        runCustomCommand(device, schedule, "run")
                    } else if (deviceConfig.capability == "Shade") {
                        // WindowShade position: 0 = fully closed, 100 = fully open.
                        device.setPosition(schedule.desiredLevel)
                        logDebug "$device shade position set to $schedule.desiredLevel%"
                    } else if (schedule.desiredState == "on") {
                        if (deviceConfig.capability == "Dimmer") {
                            if (activateOnBeforeLevelBool) {
                                device.on()
                                logDebug "$device turned on"
                            }
                            device.setLevel(schedule.desiredLevel)
                            logDebug "$device set to $schedule.desiredLevel"
                        } else {
                            device.on()
                            logDebug "$device turned on"
                        }
                    } else {
                        device.off()
                        logDebug "$device turned off"
                    }
                } else {
                    logDebug "Scheduled date is in the past, skipping run for Device: $device; schedule: $schedule"
                }
            } else {
                // If schedule is paused it should never be scheduled anyway
                logDebug "Schedule is paused, skipping run for Device: $device; schedule: $schedule"
            }
        } else {
            String activationState = activationSwitch?.currentValue("switch")?.toString() ?: "unavailable"
            logDebug "Switch $activationSwitch is $activationState instead of $activationSwitchOnOff, skipping run for Device: $device; schedule: $schedule"
        }
    } else {
        logDebug "Mode of $location.mode is not one of $mode, skipping run for Device: $device; schedule: $schedule"
    }
}

// Get new sunrise/sunset and Hub Variable times
def refreshVariables(evt) {
    logDebug "refreshVariables called"
    updateSunriseAndSet()
    updateVariableTimes()
}

def logsOff() {
    logDebug "logsOff() called - All App logging auto disabled"
    app?.updateSetting("logEnableBool", [value: "false", type: "bool"])
}

void appButtonHandler(btn) {
    if (btn == "updateButton") updated()
    if (btn == "refreshOAuthToken") createAccessToken()
    if (btn == "restoreStateButton") restoreState(true)
    else if (btn.startsWith("sunUnChecked|")) state.sunUnCheckedBox = btn.minus("sunUnChecked|")
    else if (btn.startsWith("sunChecked|")) state.sunCheckedBox = btn.minus("sunChecked|")
    else if (btn.startsWith("monUnChecked|")) state.monUnCheckedBox = btn.minus("monUnChecked|")
    else if (btn.startsWith("monChecked|")) state.monCheckedBox = btn.minus("monChecked|")
    else if (btn.startsWith("tueUnChecked|")) state.tueUnCheckedBox = btn.minus("tueUnChecked|")
    else if (btn.startsWith("tueChecked|")) state.tueCheckedBox = btn.minus("tueChecked|")
    else if (btn.startsWith("wedUnChecked|")) state.wedUnCheckedBox = btn.minus("wedUnChecked|")
    else if (btn.startsWith("wedChecked|")) state.wedCheckedBox = btn.minus("wedChecked|")
    else if (btn.startsWith("thuUnChecked|")) state.thuUnCheckedBox = btn.minus("thuUnChecked|")
    else if (btn.startsWith("thuChecked|")) state.thuCheckedBox = btn.minus("thuChecked|")
    else if (btn.startsWith("friUnChecked|")) state.friUnCheckedBox = btn.minus("friUnChecked|")
    else if (btn.startsWith("friChecked|")) state.friCheckedBox = btn.minus("friChecked|")
    else if (btn.startsWith("satUnChecked|")) state.satUnCheckedBox = btn.minus("satUnChecked|")
    else if (btn.startsWith("satChecked|")) state.satCheckedBox = btn.minus("satChecked|")
    else if (btn.startsWith("pauseUnChecked|")) state.pauseUnCheckedBox = btn.minus("pauseUnChecked|")
    else if (btn.startsWith("pauseChecked|")) state.pauseCheckedBox = btn.minus("pauseChecked|")
    else if (btn.startsWith("sunTimeUnChecked|")) state.sunTimeUnCheckedBox = btn.minus("sunTimeUnChecked|")
    else if (btn.startsWith("sunTimeChecked|")) state.sunTimeCheckedBox = btn.minus("sunTimeChecked|")
    else if (btn.startsWith("sunsetUnChecked|")) state.sunsetUnCheckedBox = btn.minus("sunsetUnChecked|")
    else if (btn.startsWith("sunsetChecked|")) state.sunsetCheckedBox = btn.minus("sunsetChecked|")
    else if (btn.startsWith("toggleEarlierLater|")) state.toggleEarlierLater = btn.minus("toggleEarlierLater|")
    else if (btn.startsWith("sunTimeSecondaryUnChecked|")) state.sunTimeSecondaryUnChecked = btn.minus("sunTimeSecondaryUnChecked|")
    else if (btn.startsWith("sunTimeSecondaryChecked|")) state.sunTimeSecondaryChecked = btn.minus("sunTimeSecondaryChecked|")
    else if (btn.startsWith("sunsetSecondaryUnChecked|")) state.sunsetSecondaryUnChecked = btn.minus("sunsetSecondaryUnChecked|")
    else if (btn.startsWith("sunsetSecondaryChecked|")) state.sunsetSecondaryChecked = btn.minus("sunsetSecondaryChecked|")
    else if (btn.startsWith("useVariableTimeSecondaryUnChecked|")) state.useVariableTimeSecondaryUnChecked = btn.minus("useVariableTimeSecondaryUnChecked|")
    else if (btn.startsWith("useVariableTimeSecondaryChecked|")) state.useVariableTimeSecondaryChecked = btn.minus("useVariableTimeSecondaryChecked|")
    else if (btn.startsWith("addNew|")) state.addRunTime = btn.minus("addNew|")
    else if (btn.startsWith("removeRunTime|")) state.removeRunTime = btn.minus("removeRunTime|")
    else if (btn.startsWith("setCapabilityShade|")) state.setCapabilityShade = btn.minus("setCapabilityShade|")
    else if (btn.startsWith("setCapabilityDimmer|")) state.setCapabilityDimmer = btn.minus("setCapabilityDimmer|")
    else if (btn.startsWith("setCapabilitySwitch|")) state.setCapabilitySwitch = btn.minus("setCapabilitySwitch|")
    else if (btn.startsWith("setCapabilityButton|")) state.setCapabilityButton = btn.minus("setCapabilityButton|")
    else if (btn.startsWith("setCapabilityLock|")) state.setCapabilityLock = btn.minus("setCapabilityLock|")
    else if (btn.startsWith("setCapabilityDoor|")) state.setCapabilityDoor = btn.minus("setCapabilityDoor|")
    else if (btn.startsWith("setCapabilityCustom|")) state.setCapabilityCustom = btn.minus("setCapabilityCustom|")
    else if (btn.startsWith("desiredState|")) state.desiredState = btn.minus("desiredState|")
    else if (btn.startsWith("useVariableTimeUnChecked|")) state.useVariableTimeUnChecked = btn.minus("useVariableTimeUnChecked|")
    else if (btn.startsWith("useVariableTimeChecked|")) state.useVariableTimeChecked = btn.minus("useVariableTimeChecked|")
    else if (btn.startsWith("restoreToggle|")) state.restoreToggle = btn.minus("restoreToggle|")
    else if (btn.startsWith("unlinkSchedule|")) state.unlinkSchedule = btn.minus("unlinkSchedule|")
    else if (btn.startsWith("toggleSkipComparison|")) state.toggleSkipComparison = btn.minus("toggleSkipComparison|")
}


//**** Functions ****//

def updateSunriseAndSet() {
    getSelectedDevices().each { dev ->
        state.devices["$dev.id"].schedules.each { scheduleId, schedule ->
            if (schedule.sunTime) {
                logDebug "Updating Sunrise/Sunset for Device: $dev; Schedule: $scheduleId, Offset: ${schedule.offset}"
                def offsetRiseAndSet = getSunriseAndSunset(sunriseOffset: schedule.offset, sunsetOffset: schedule.offset)
                if (schedule.sunset) {
                    schedule.startTime = offsetRiseAndSet.sunset.toString()
                } else {
                    schedule.startTime = offsetRiseAndSet.sunrise.toString()
                }
            }

            def secondary = ensureSecondaryTimeConfig(schedule)
            if (secondary.sunTime) {
                logDebug "Updating Secondary Sunrise/Sunset for Device: $dev; Schedule: $scheduleId, Offset: ${secondary.offset}"
                def secondaryRiseAndSet = getSunriseAndSunset(sunriseOffset: secondary.offset, sunsetOffset: secondary.offset)
                if (secondary.sunset) {
                    secondary.startTime = secondaryRiseAndSet.sunset.toString()
                } else {
                    secondary.startTime = secondaryRiseAndSet.sunrise.toString()
                }
            }
        }
    }
}

def variableChangeHandler(evt) {
    logDebug "Hub Variable Changed: ${evt.name} -> ${evt.value}"
    updated()
}

def updateVariableTimes() {
    getSelectedDevices().each { dev ->
        state.devices["$dev.id"].schedules.each { scheduleId, schedule ->
            if (schedule.useVariableTime && schedule.variableTime) {
                def varTime = getGlobalVar(schedule.variableTime)
                if (varTime != null) {
                    // If the Hub Variable is just a date, then the time will be 99:99:99.999-9999. Replace that with midnight of current timezone.
                    def startTime = varTime.value.replace("99:99:99.999-9999", "00:00:00.000" + new Date().format("XX"))
                    if (schedule.offset && schedule.offset != 0) {
                        dateStr = getDateFromDateTimeString(startTime)
                        def formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ")
                        def date = ZonedDateTime.parse(startTime.replace("9999-99-99", "2000-01-01"), formatter) // Random date substitute, doesn't matter
                        date = date.plusMinutes(schedule.offset)

                        if (dateStr.equals("9999-99-99")) {
                            // When adding offsets for time only vars, it messes up the default 9999-99-99 format so we need to reformat it that way
                            formatter = DateTimeFormatter.ofPattern("'9999-99-99T'HH:mm:ss.SSSXX")
                            startTime = date.format(formatter)
                        } else {
                            formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXX")
                            startTime = date.format(formatter)
                        }
                    }
                    schedule.startTime = startTime
                }
            }

            def secondary = ensureSecondaryTimeConfig(schedule)
            if (secondary.useVariableTime && secondary.variableTime) {
                def varTime = getGlobalVar(secondary.variableTime)
                if (varTime != null) {
                    def startTime = varTime.value.replace("99:99:99.999-9999", "00:00:00.000" + new Date().format("XX"))
                    if (secondary.offset && secondary.offset != 0) {
                        dateStr = getDateFromDateTimeString(startTime)
                        def formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ")
                        def date = ZonedDateTime.parse(startTime.replace("9999-99-99", "2000-01-01"), formatter)
                        date = date.plusMinutes(secondary.offset)

                        if (dateStr.equals("9999-99-99")) {
                            formatter = DateTimeFormatter.ofPattern("'9999-99-99T'HH:mm:ss.SSSXX")
                            startTime = date.format(formatter)
                        } else {
                            formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXX")
                            startTime = date.format(formatter)
                        }
                    }
                    secondary.startTime = startTime
                }
            }
        }
    }
}

def buildCron() {
    logDebug "buildCron called"

    state.devices.each { deviceId, deviceConfigs ->
        deviceConfigs.schedules.each { scheduleId, schedule ->
            def timeConfig = getEffectiveTimeConfig(schedule).config
            if (timeConfig?.startTime) {
                String formattedTime = getTimeFromDateTimeString(timeConfig.startTime)
                String hours = formattedTime.substring(0, formattedTime.length() - 3)
                String minutes = formattedTime.substring(3)

                String days = ""
                if (schedule.sun) days = "SUN,"
                if (schedule.mon) days += "MON,"
                if (schedule.tue) days += "TUE,"
                if (schedule.wed) days += "WED,"
                if (schedule.thu) days += "THU,"
                if (schedule.fri) days += "FRI,"
                if (schedule.sat) days += "SAT,"

                if (days != "") {
                    days = days.substring(0, days.length() - 1)  // Chop off last ","
                    schedule.days = days
                    schedule.cron = "0 ${minutes} ${hours} ? * ${days} *"
                    logDebug "deviceId: $deviceId; scheduleId: $scheduleId; Generated cron: ${schedule.cron}"
                }
            }
        }
    }
}


def handleHubBootUp(evt) {
    logDebug "handleHubBootUp called"
    updated()

    // Check advanced config to see if we should restore states after boot up
    if (restoreAfterBootBool) {
        if (pauseBool) {
            logDebug "Restore after boot skipped - app is paused"
            return
        }

        if (modeBool && !mode.contains(location.mode)) {
            logDebug "Restore after boot skipped - mode is not correct; current mode ${location.mode} not in $mode"
            return
        }

        if (!activationSwitchConditionMet()) {
            logDebug "Restore after boot skipped - activation switch condition not met"
            return
        }

        logDebug "Restore after boot enabled - restoring device states"
        restoreState()
    } else {
        logDebug "Restore after boot disabled - skipping restore"
    }
}

def handleModeChange(evt) {
    String currentMode = evt?.value ?: location?.mode
    // Remember the mode we came from (the event doesn't carry it); recorded before any early return
    String previousMode = state.lastMode
    state.lastMode = currentMode
    logDebug "Mode changed to ${currentMode} (from ${previousMode ?: 'unknown'})"

    if (!modeBool) {
        logDebug "Mode change handling skipped - mode restriction disabled"
        return
    }

    if (pauseBool) {
        logDebug "Mode change handling skipped - app is paused"
        return
    }

    if (!activationSwitchConditionMet()) {
        String activationState = activationSwitch?.currentValue("switch")?.toString() ?: "unavailable"
        logDebug "Mode change handling skipped - activation switch condition not met - ${activationState} is not ${activationSwitchOnOff}"
        return
    }

    List<String> selectedModes = []
    if (mode instanceof Collection) {
        selectedModes.addAll(mode.findAll { it })
    } else if (mode) {
        selectedModes << mode
    }

    boolean modeIsSelected = selectedModes?.contains(currentMode)

    if (!modeIsSelected) {
        if (turnOffUnselectedModesBool) {
            logDebug "Mode ${currentMode} is not selected - turning off all controllable devices"
            turnOffDevicesForModeRestriction()
        }
        return
    }

    if (restoreAfterModeChangeBool) {
        // A previous mode that is unknown (e.g. just after an update) is treated as unselected, so restore still happens
        if (restoreOnlyFromUnselectedModeBool && previousMode && selectedModes.contains(previousMode)) {
            logDebug "Mode change ${previousMode} -> ${currentMode} is between selected modes - restore skipped"
            return
        }
        logDebug "Mode ${currentMode} is selected - restoring devices to latest schedule"
        restoreState()
    }
}

/* * Function to get the last run time from a cron expression.
 * It searches for the most recent time before now, going back up to 7 days.
 */
private Date getPreviousRunFromCron(String cronString) {
    def cron = new CronExpression(cronString)
    def now = new Date()
    def searchStart = new Date(now.time - (7L * 24L * 60L * 60L * 1000L))

    def candidate = cron.getTimeAfter(searchStart)
    def lastRun = null

    while (candidate && candidate.before(now)) {
        lastRun = candidate
        candidate = cron.getTimeAfter(candidate)
    }

    return lastRun
}

/* Function to set devices to last scheduled state */
private restoreState(shouldUpdate = false) {
    logDebug "Restoring device states"
    if (shouldUpdate) {
        updated()
    }

    // Process each device
    getSelectedDevices().each { dev ->
        def deviceConfig = state.devices[dev.id]

        if (deviceConfig) {
            // Find most recent applicable schedule
            def mostRecentSchedule = null
            def mostRecentScheduleTime = null

            // Go through all schedules for this device
            deviceConfig.schedules.each { scheduleId, schedule ->
                // Skip paused schedules
                if (schedule.pause) {
                    return
                }

                def previousRun
                if (schedule.useVariableTime) {
                    // Use schedule.startTime instead of grabbing the variable time directly because we've already applied offsets
                    def dateStr = getDateFromDateTimeString(schedule.startTime)
                    if (dateStr.equals("9999-99-99")){ // this indicates the Hub Variable is only a time, not datetime
                        try {
                            previousRun = getPreviousRunFromCron(schedule.cron)
                        } catch (Exception e) {
                            logWarn "Failed to get previous run from cron for schedule ${scheduleId}, cron ${schedule.cron}: ${e.message}"
                        }
                    } else {
                        def parsedDate = parseDateTime(schedule.startTime)
                        if (parsedDate < new Date()) {
                            previousRun = parsedDate
                        }
                    }
                } else {
                    try {
                        previousRun = getPreviousRunFromCron(schedule.cron)
                    } catch (Exception e) {
                        logWarn "Failed to get previous run from cron for schedule ${scheduleId}, cron ${schedule.cron}: ${e.message}"
                    }
                }

                logDebug "previousRun for ${schedule.cron} is $previousRun"
                if (!mostRecentScheduleTime || previousRun > mostRecentScheduleTime) {
                    mostRecentScheduleTime = previousRun
                    mostRecentSchedule = schedule
                }
            }

            // If schedule was found, apply it
            if (mostRecentSchedule) {
                String restoreTarget = deviceConfig.capability == "Shade" ? "position ${mostRecentSchedule.desiredLevel}%" :
                                       (deviceConfig.capability == "Custom" ? formatCustomCommand(mostRecentSchedule, dev) : mostRecentSchedule.desiredState)
                logDebug "Found most recent schedule for $dev: $restoreTarget at $mostRecentScheduleTime"

                if (mostRecentSchedule.restore == null) {
                    mostRecentSchedule.restore = true
                }

                // Skip if restore is not enabled
                if (!mostRecentSchedule.restore) {
                    logDebug "Skipping restore for $dev - restore at boot not enabled for this schedule"
                    return
                }

                // Do not suppress a valid restore command merely because the current
                // value matches. Hubitat currentValue() reflects the last reported status
                // and may be stale after a reboot, power loss, missed device report, or
                // physical change. The user's explicit greater/less rule remains the only
                // current-value-based reason to skip an otherwise valid restore.
                if (deviceConfig.capability == "Button") {
                    ensureButtonScheduleDefaults(mostRecentSchedule, dev)
                    String validationError = getButtonScheduleValidationError(mostRecentSchedule, dev)
                    if (!validationError) {
                        dev."$mostRecentSchedule.buttonAction"(mostRecentSchedule.buttonNumber)
                        logDebug "$dev restored: $mostRecentSchedule.buttonAction $mostRecentSchedule.buttonNumber triggered"
                    } else {
                        logError "Cannot restore button schedule for $dev: $validationError (action: ${mostRecentSchedule.buttonAction}, number: ${mostRecentSchedule.buttonNumber})"
                    }
                } else if (deviceConfig.capability == "Lock") {
                    def lockAction = mostRecentSchedule.lockAction ?: "lock"
                    if (lockAction == "lock") {
                        dev.lock()
                        logDebug "$dev restored: locked"
                    } else if (lockAction == "unlock") {
                        dev.unlock()
                        logDebug "$dev restored: unlocked"
                    }
                } else if (deviceConfig.capability == "Door") {
                    def doorAction = mostRecentSchedule.doorAction ?: "close"
                    if (doorAction == "open") {
                        dev.open()
                        logDebug "$dev restored: opened"
                    } else if (doorAction == "close") {
                        dev.close()
                        logDebug "$dev restored: closed"
                    }
                } else if (deviceConfig.capability == "Custom") {
                    runCustomCommand(dev, mostRecentSchedule, "restore")
                } else if (deviceConfig.capability == "Shade") {
                    Integer currentPosition = toIntOrNull(dev?.currentValue("position"))
                    Integer desiredPosition = toIntOrNull(mostRecentSchedule.desiredLevel)
                    if (desiredPosition == null) {
                        logDebug "Skipping restore for $dev - desired position is null"
                    } else if (currentPosition == null) {
                        logDebug "Current Position for $dev is null, will set to desired position of $desiredPosition%"
                        dev.setPosition(desiredPosition)
                    } else {
                        boolean skipRestore = false
                        if (onlyRunWhenNotAlreadySetBool) {
                            String comparison = (mostRecentSchedule.skipComparison ?: "select").toString().toLowerCase()
                            if (comparison == "-") {
                                comparison = "select"
                            }
                            if (["greater", "less"].contains(comparison) && currentPosition != null && desiredPosition != null) {
                                skipRestore = (comparison == "greater" && currentPosition > desiredPosition) ||
                                              (comparison == "less" && currentPosition < desiredPosition)
                                if (skipRestore) {
                                    logDebug "Skipping restore for $dev - current position $currentPosition ${comparison == 'greater' ? '>' : '<'} desired position $desiredPosition"
                                }
                            }
                        }
                        if (!skipRestore) {
                            dev.setPosition(mostRecentSchedule.desiredLevel)
                            logDebug "$dev restored to shade position $mostRecentSchedule.desiredLevel%"
                        }
                    }
                } else if (mostRecentSchedule.desiredState == "on") {
                    if (deviceConfig.capability == "Dimmer") {
                        Integer currentLevel = toIntOrNull(dev?.currentValue("level"))
                        Integer desiredLevel = toIntOrNull(mostRecentSchedule.desiredLevel)
                        String currentSwitch = dev?.currentValue("switch")

                        if (desiredLevel == null) {
                            logDebug "Skipping restore for $dev - desired level is null"
                        } else {
                            boolean skipRestore = false
                            if (currentLevel == null) {
                                logDebug "Current Level for $dev is null, will set to desired level of $desiredLevel"
                            } else if (onlyRunWhenNotAlreadySetBool) {
                                String comparison = (mostRecentSchedule.skipComparison ?: "select").toString().toLowerCase()
                                if (comparison == "-") {
                                    comparison = "select"
                                }
                                if (["greater", "less"].contains(comparison) && currentLevel != null && desiredLevel != null && currentSwitch != null) {
                                    skipRestore = currentSwitch == "on" &&
                                                  ((comparison == "greater" && currentLevel > desiredLevel) ||
                                                  (comparison == "less" && currentLevel < desiredLevel))
                                    if (skipRestore) {
                                        logDebug "Skipping restore for $dev - current level $currentLevel ${comparison == 'greater' ? '>' : '<'} desired level $desiredLevel"
                                    }
                                }
                            }
                            if (!skipRestore) {
                                if (activateOnBeforeLevelBool) {
                                    dev.on()
                                }
                                dev.setLevel(desiredLevel)
                                logDebug "$dev restored to brightness level $desiredLevel"
                            }
                        }
                    } else {
                        dev.on()
                        logDebug "$dev restored to ON"
                    }
                } else {
                    dev.off()
                    logDebug "$dev restored to OFF"
                }
            } else {
                logDebug "No applicable schedule found for $dev to restore state after reboot"
            }
        }
    }
}

private void turnOffDevicesForModeRestriction() {
    getSelectedDevices().each { dev ->
        def deviceConfig = state.devices[dev.id]

        if (!deviceConfig) {
            return
        }

        // Skip buttons - they don't have an "off" state
        if (deviceConfig.capability == "Button") {
            logDebug "Skipping turn off for $dev - device is configured as a button"
            return
        }

        // Skip custom command devices - there is no generic "off" for an arbitrary command
        if (deviceConfig.capability == "Custom") {
            logDebug "Skipping turn off for $dev - device is configured for custom commands"
            return
        }

        // Handle locks - lock them when mode changes to unselected
        if (deviceConfig.capability == "Lock") {
            if (dev.hasCommand("lock")) {
                dev.lock()
                logDebug "$dev locked due to mode restriction"
            }
            return
        }

        // Handle garage doors/gates - close them when mode changes to unselected
        if (deviceConfig.capability == "Door") {
            if (dev.hasCommand("close")) {
                dev.close()
                logDebug "$dev closed due to mode restriction"
            }
            return
        }

        // Handle shades - close them when mode changes to unselected
        if (deviceConfig.capability == "Shade") {
            if (dev.hasCommand("close")) {
                dev.close()
                logDebug "$dev shade closed due to mode restriction"
            } else if (dev.hasCommand("setPosition")) {
                dev.setPosition(0)
                logDebug "$dev shade set to 0% due to mode restriction"
            } else {
                logDebug "$dev does not support close() or setPosition() - skipping mode restriction shutdown"
            }
            return
        }

        // Handle switches and dimmers
        if (dev.hasCommand("off")) {
            dev.off()
            logDebug "$dev turned off due to mode restriction"
        } else {
            logDebug "$dev does not support off() command - skipping mode restriction shutdown"
        }
    }
}

private getHubVariableList() {
    def variables = [:]

    // Create a map of variable names to their name & value concatenation
    def allVariables = getGlobalVarsByType("datetime")
    allVariables.keySet().toList().sort { a, b ->
        a.toString().toLowerCase() <=> b.toString().toLowerCase()
    }.each { key ->
        def value = allVariables[key]
        variables[key] = "$key: ${value.value}"
    }
    return variables
}

private getValueForHubVariable(name) {
    def val = getGlobalVar(name)
    if (val != null) {
        return val.value
    }
    return null
}

private formatHubVariableNameWithTime(hubVariable, startTime) {
    def dtString = ""
    def date = getDateFromDateTimeString(startTime)
    if (!date.equals("9999-99-99")) {
        dtString += "$date"
    }
    def time = getTimeFromDateTimeString(startTime)
    if (!time.equals("99:99")) {
        if (dtString.length() > 0) {
            dtString += "<br>"
        }
        dtString += formatTimeAmPm(time)
    }
    return "$hubVariable<br>($dtString)"
}

private parseDateTime (String dateStr) {
    if (!dateStr) {
        return null
    }

    if (dateStr == "00000000000Select000000000000") {
        return null
    }

    try {
        // Try ISO format first
        def todayDateString = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        dateStr = dateStr.replace("yyyy-mm-dd", todayDateString).replace("9999-99-99", todayDateString).replace("sss-zzzz", "000-0000")
        return new Date().parse("yyyy-MM-dd'T'HH:mm:ss.SSSZ", dateStr)
    } catch (Exception e1) {
        try {
            // Try the other format
            return new Date().parse("EEE MMM dd HH:mm:ss zzz yyyy", dateStr)
        } catch (Exception e2) {
            logError "Failed to parse date: ${dateStr}. Exception 1: ${e1.message}, Exception 2: ${e2.message}"
            return null
        }
    }
}

private Long buildScheduleSortKey(Map schedule) {
    if (!schedule) {
        return Long.MAX_VALUE
    }

    try {
        def effectiveInfo = getEffectiveTimeConfig(schedule)
        Map config = effectiveInfo?.config ?: [:]

        List<String> candidates = []
        if (config.startTime) {
            candidates << config.startTime.toString()
        }
        if (schedule.startTime) {
            candidates << schedule.startTime.toString()
        }

        def secondary = schedule.secondaryTime
        if (secondary instanceof Map && secondary.startTime) {
            candidates << secondary.startTime.toString()
        }

        for (String candidate : candidates) {
            Long minutes = extractMinutesFromStartTime(candidate)
            if (minutes != null) {
                return minutes
            }
        }
    } catch (Exception e) {
        logError "Error determining schedule sort key: ${e.message}"
    }

    return Long.MAX_VALUE
}

private Long extractMinutesFromStartTime(String startTime) {
    if (!startTime) {
        return null
    }

    def matcher = startTime =~ /(\d{1,2}):(\d{2})/
    if (matcher.find()) {
        Integer hours = matcher.group(1).toInteger()
        Integer minutes = matcher.group(2).toInteger()
        return (hours * 60L) + minutes
    }

    def parsed = parseDateTime(startTime)
    if (parsed) {
        Integer hours = (parsed.format("HH") as Integer)
        Integer minutes = (parsed.format("mm") as Integer)
        return (hours * 60L) + minutes
    }

    return null
}

private getTimeFromDateTimeString(dt) {
    return dt.substring(11, dt.length() - 12)
}

// Display-only helper: converts a raw 24-hour "HH:mm" string (as produced by
// getTimeFromDateTimeString) into 12-hour "h:mm AM/PM" format for the UI.
// Non-time strings (placeholders like "Select", "99:99", etc.) are returned unchanged.
private String formatTimeAmPm(String time) {
    if (!time) return time
    def matcher = time =~ /^(\d{1,2}):(\d{2})$/
    if (!matcher.matches()) return time
    int hour = matcher.group(1).toInteger()
    String minute = matcher.group(2)
    String ampm = hour >= 12 ? "PM" : "AM"
    int hour12 = hour % 12
    if (hour12 == 0) hour12 = 12
    return "${hour12}:${minute} ${ampm}"
}

// Best-effort conversion of a device attribute value (or schedule field) to an
// Integer for level/position comparisons. Returns null if it can't be parsed,
// so callers can fall back to always running the command rather than guessing.
private Integer toIntOrNull(val) {
    if (val == null) return null
    if (val instanceof Number) return (val as Number).intValue()
    try {
        return val.toString().toBigDecimal().intValue()
    } catch (Exception ignored) {
        return null
    }
}

private getDateFromDateTimeString(dt) {
    return dt.tokenize("T")[0]
}

// Formating function for consistency and ease of changing style
def getFormat(type, myText = "") {
    if (type == "title") return "<h3 style='color:#2196F3; font-weight: bold; margin-bottom: 15px;'>${myText}</h3>"
    if (type == "blueRegular") return "<div style='color:#2196F3; font-weight: bold; font-size: 16px; padding: 5px 0;'>${myText}</div>"
    if (type == "noticable") return "<div style='color:#FF5722; font-weight: 500; padding: 3px 0;'>${myText}</div>"
    if (type == "important") return "<div style='color:#00BCD4; font-weight: 500; padding: 3px 0;'>${myText}</div>"
    if (type == "lessImportant") return "<div style='color:#4CAF50; font-weight: normal; padding: 3px 0;'>${myText}</div>"
    if (type == "header") return "<div style='color:var(--sm-text-strong, #212121); font-weight: bold; font-size: 16px; margin-top: 15px; margin-bottom: 5px;'>${myText}</div>"
    if (type == "important2") return "<div style='color:var(--sm-text-muted, #424242); font-weight: normal;'>${myText}</div>"
}

// Helper to generate & format a button
String buttonLink(String btnName, String linkText, color = "#2196F3", font = "15px", String displayText = null) {
    def tokens = btnName.tokenize('|')
    def action = tokens ? tokens[0] : null
    def deviceId = tokens.size() > 1 ? tokens[1] : null
    def scheduleId = tokens.size() > 2 ? tokens[2] : null
    def extra = tokens.size() > 3 ? tokens[3] : null
    // displayText lets the visible label differ from linkText, which is also passed
    // verbatim into the popup JS (e.g. so a time input still gets a raw 24h value
    // while the table can show a friendlier 12-hour label).
    String shown = displayText ?: linkText

    if (["editStartTime", "newOffset", "desiredLevel", "selectVariableStartTime", "copySchedule", "customCommand"].contains(action)) {
        String extraParam = extra ? ", \"${extra}\"" : ""
        return """<span role="button" id="${btnName}" onclick='event.preventDefault(); event.stopPropagation(); ${action}Popup("${deviceId}","${scheduleId}", "${linkText}"${extraParam}); return false;' style='color:$color;cursor:pointer;font-size:$font;font-weight:500;padding:2px 4px;border-radius:4px;transition:all 0.3s ease;display:inline-block'>${shown}</span>"""
    }

    String clickHandler = "buttonClick(this)"
    if (action?.startsWith("setCapability") && deviceId) {
        int linkedScheduleCount = 0
        state.devices?.get(deviceId)?.schedules?.each { capabilityScheduleId, capabilitySchedule ->
            if (capabilitySchedule?.linkGroup) linkedScheduleCount++
        }

        if (linkedScheduleCount > 0) {
            String scheduleLabel = linkedScheduleCount == 1 ? "1 linked schedule" : "${linkedScheduleCount} linked schedules"
            String groupLabel = linkedScheduleCount == 1 ? "its linked group" : "their linked groups"
            clickHandler = "event.preventDefault(); event.stopPropagation(); confirmButtonClick(this, 'Change Device Type', 'Changing the device type will unlink ${scheduleLabel} from ${groupLabel}. Continue?'); return false;"
        }
    }

    return """<div class='form-group'><input type='hidden' name='${btnName}.type' value='button'></div><div><div class='submitOnChange' onclick="${clickHandler}" style='color:$color;cursor:pointer;font-size:$font;font-weight:500;padding:2px 4px;border-radius:4px;transition:all 0.3s ease;display:inline-block'>$shown</div></div><input type='hidden' name='settings[$btnName]' value=''>"""
}

// A table cell link that opens a popup. jsCall is a JavaScript call using double quotes only
// (it sits in a single-quoted onclick); its values must come from the app, not from user input.
String popupCell(String id, String jsCall, String label) {
    return """<span role="button" id="${id}" onclick='event.preventDefault(); event.stopPropagation(); ${jsCall}; return false;' style='color:#2196F3;cursor:pointer;font-size:15px;font-weight:500;padding:2px 4px;border-radius:4px;transition:all 0.3s ease;display:inline-block'>${label}</span>"""
}

// Generate a new, empty schedule
static LinkedHashMap<String, Object> generateDefaultSchedule() {
    return [
            sunTime        : false,
            sunset         : true,
            offset         : 0,
            sun            : true,
            mon            : true,
            tue            : true,
            wed            : true,
            thu            : true,
            fri            : true,
            sat            : true,
            startTime      : "00000000000Select000000000000",
            cron           : "",
            days           : "",
            pause          : false,
            desiredState   : "on",
            desiredLevel   : 100,
            useVariableTime: false,
            variableTime   : null,
            buttonNumber   : null,
            buttonAction   : null,
            lockAction     : "lock",      // For lock devices: "lock" or "unlock"
            doorAction     : "close",     // For garage door/gate devices: "open" or "close"
            customCommand  : null,        // For custom command devices: name of the device command to run
            customArgs     : [],          // For custom command devices: parameter values as entered (converted when run)
            restore        : true,
            earlierLater   : "select",
            skipComparison : "select",
            linkGroup      : null,       // when set, edits to this schedule mirror to all other schedules sharing the same linkGroup
            secondaryTime  : generateDefaultSecondaryTime()
    ]
}

static LinkedHashMap<String, Object> generateDefaultSecondaryTime() {
    return [
            sunTime        : false,
            sunset         : true,
            offset         : 0,
            startTime      : "00000000000Select000000000000",
            useVariableTime: false,
            variableTime   : null
    ]
}

private Map ensureSecondaryTimeConfig(Map schedule) {
    if (!schedule.secondaryTime) {
        schedule.secondaryTime = generateDefaultSecondaryTime()
    } else {
        if (!schedule.secondaryTime.containsKey('sunTime')) schedule.secondaryTime.sunTime = false
        if (!schedule.secondaryTime.containsKey('sunset')) schedule.secondaryTime.sunset = true
        if (!schedule.secondaryTime.containsKey('offset') || schedule.secondaryTime.offset == null) schedule.secondaryTime.offset = 0
        if (!schedule.secondaryTime.containsKey('startTime') || schedule.secondaryTime.startTime == null) schedule.secondaryTime.startTime = "00000000000Select000000000000"
        if (!schedule.secondaryTime.containsKey('useVariableTime')) schedule.secondaryTime.useVariableTime = false
        if (!schedule.secondaryTime.containsKey('variableTime')) schedule.secondaryTime.variableTime = null
    }
    return schedule.secondaryTime
}

private Map getEffectiveTimeConfig(Map schedule) {
    Map primary = [
            startTime      : schedule.startTime,
            useVariableTime: schedule.useVariableTime,
            variableTime   : schedule.variableTime,
            sunTime        : schedule.sunTime,
            sunset         : schedule.sunset,
            offset         : schedule.offset
    ]

    Map secondary = ensureSecondaryTimeConfig(schedule)
    String selection = (schedule.earlierLater ?: "select").toString().toLowerCase()

    if (!dualTimeBool || !["earlier", "later"].contains(selection)) {
        return [config: primary, isSecondary: false]
    }

    Map primaryInfo = buildTimeComparisonInfo(primary)
    Map secondaryInfo = buildTimeComparisonInfo(secondary)

    if (!primaryInfo.parsedDate && !secondaryInfo.parsedDate) {
        return [config: primary, isSecondary: false]
    }
    if (!primaryInfo.parsedDate) {
        return [config: secondary, isSecondary: true]
    }
    if (!secondaryInfo.parsedDate) {
        return [config: primary, isSecondary: false]
    }

    boolean chooseSecondary = false
    if (selection == "earlier") {
        chooseSecondary = shouldChooseSecondary(primaryInfo, secondaryInfo, true)
    } else if (selection == "later") {
        chooseSecondary = shouldChooseSecondary(primaryInfo, secondaryInfo, false)
    }

    return chooseSecondary ? [config: secondary, isSecondary: true] : [config: primary, isSecondary: false]
}

private Map buildTimeComparisonInfo(Map config) {
    Map result = [
            parsedDate        : null,
            secondsOfDay      : null,
            isDateTimeVariable: false
    ]

    if (!config) {
        return result
    }

    String startTime = config.startTime?.toString()
    if (!startTime) {
        return result
    }

    def parsed = parseDateTime(startTime)
    if (!parsed) {
        return result
    }

    result.parsedDate = parsed

    try {
        Integer hours = parsed.format("HH") as Integer
        Integer minutes = parsed.format("mm") as Integer
        Integer seconds = parsed.format("ss") as Integer
        result.secondsOfDay = (hours * 3600L) + (minutes * 60L) + seconds
    } catch (Exception ignored) {
        // leave secondsOfDay as null when formatting fails
    }

    if (config.useVariableTime && config.variableTime) {
        try {
            String dateToken = getDateFromDateTimeString(startTime)
            if (dateToken && dateToken != "9999-99-99") {
                result.isDateTimeVariable = true
            }
        } catch (Exception ignored) {
            // If we cannot extract the date token, default to treating it as time-only
        }
    }

    return result
}

private boolean shouldChooseSecondary(Map primaryInfo, Map secondaryInfo, boolean chooseEarlier) {
    Date primaryCompare
    Date secondaryCompare

    if (primaryInfo.isDateTimeVariable && secondaryInfo.isDateTimeVariable) {
        primaryCompare = primaryInfo.parsedDate
        secondaryCompare = secondaryInfo.parsedDate
    } else if (primaryInfo.isDateTimeVariable) {
        primaryCompare = primaryInfo.parsedDate
        secondaryCompare = alignToReferenceDate(primaryCompare, secondaryInfo)
    } else if (secondaryInfo.isDateTimeVariable) {
        secondaryCompare = secondaryInfo.parsedDate
        primaryCompare = alignToReferenceDate(secondaryCompare, primaryInfo)
    }

    if (primaryCompare && secondaryCompare) {
        if (chooseEarlier) {
            return secondaryCompare.before(primaryCompare)
        }
        return secondaryCompare.after(primaryCompare)
    }

    Long primarySeconds = primaryInfo.secondsOfDay as Long
    Long secondarySeconds = secondaryInfo.secondsOfDay as Long

    if (primarySeconds == null && secondarySeconds == null) {
        return false
    }
    if (primarySeconds == null) {
        return true
    }
    if (secondarySeconds == null) {
        return false
    }

    if (chooseEarlier) {
        return secondarySeconds < primarySeconds
    }
    return secondarySeconds > primarySeconds
}

private Date alignToReferenceDate(Date reference, Map timeInfo) {
    if (!reference || !timeInfo) {
        return null
    }

    Long secondsOfDay = timeInfo.secondsOfDay as Long
    if (secondsOfDay == null) {
        return null
    }

    Calendar cal = Calendar.getInstance()
    cal.time = reference
    int hours = (int) (secondsOfDay / 3600L)
    int minutes = (int) ((secondsOfDay % 3600L) / 60L)
    int seconds = (int) (secondsOfDay % 60L)
    cal.set(Calendar.HOUR_OF_DAY, hours)
    cal.set(Calendar.MINUTE, minutes)
    cal.set(Calendar.SECOND, seconds)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.time
}

def displayTitle() {
    titleVersion()

    String str = ""
    if (pauseBool) {
        str += getFormat("noticable", "<h3>[App Paused]</h3>")
    }
    str += getFormat("blueRegular", "${appName ? appName + ' - ' : ""}${state.name}: ${"ver " + state.version}")
    str += loadThemeCSS()
    section (str) {}
}

void logDebug(msg) {
    if (logEnableBool) {
        log.debug("${app.label} - $msg")
    }
}

void logWarn(msg) {
    if (logEnableBool) {
        log.warn("${app.label} - $msg")
    }
}

void logError(msg) {
    if (logEnableBool) {
        log.error("${app.label} - $msg")
    }
}

private Integer getLoggingDurationMinutes() {
    def minutesSetting = settings?.logEnableMinutes
    Integer minutes = 60

    if (minutesSetting != null) {
        if (minutesSetting instanceof Number) {
            minutes = (minutesSetting as Number).intValue()
        } else {
            String minutesStr = minutesSetting.toString()
            if (minutesStr?.trim()) {
                try {
                    minutes = minutesStr.toInteger()
                } catch (NumberFormatException ignored) {
                    // keep default when conversion fails
                }
            }
        }
    }

    if (minutes < 0) {
        minutes = 60
    }

    return minutes
}


//**** Required Methods ****//

void initialize() {
    logDebug "initialize() called"

    subscribe(location, "systemStart", handleHubBootUp)

    if (modeBool && (turnOffUnselectedModesBool || restoreAfterModeChangeBool)) {
        subscribe(location, "mode", handleModeChange)
        state.lastMode = location?.mode?.toString()
        logDebug "Subscribed to mode change events"
    }

    if (logEnableBool) {
        Integer loggingMinutes = getLoggingDurationMinutes()
        if (loggingMinutes == 0) {
            logDebug "Logging enabled indefinitely per configuration"
        } else {
            runIn(loggingMinutes * 60, logsOff)  // Disable Logging after configured time elapsed
        }
    }

    if (pauseBool) {
        logDebug "All schedules have been manually paused. Will skip scheduling"
        return
    }

    logDebug state.devices

    // Set device cron schedules
    List scheduledDevices = getSelectedDevices()
    if (scheduledDevices) {
        scheduledDevices.sort { it.displayName.toLowerCase() }.each { dev ->
            deviceConfig = state.devices["$dev.id"]
            if (deviceConfig != null) { // Can happen when adding a new device that doesn't yet have a default config
                zone = deviceConfig.zone
                deviceConfig.schedules.each { scheduleId, sched ->
                    if (sched.cron && !sched.pause && !sched.cron.contains("Sel")) {
                        schedule(sched.cron, switchHandler, [data:[deviceId: dev.id, scheduleId: scheduleId], overwrite:false])
                        logDebug "SCHEDULED Device: $dev; DeviceId: $dev.id; ScheduleId: $scheduleId; deviceSchedule: $sched"

                        // Subscribe to Hub Variable Change Events & Register Variable Use with Hub
                        if (sched.useVariableTime && sched.variableTime != null) {
                            addInUseGlobalVar(sched.variableTime)
                            subscribe(location, "variable:${sched.variableTime}", "variableChangeHandler")
                            logDebug "Subscribed to Hub Variable Change events for variable: ${sched.variableTime}"
                        }

                        def secondary = ensureSecondaryTimeConfig(sched)
                        if (secondary.useVariableTime && secondary.variableTime != null) {
                            if (!(sched.useVariableTime && sched.variableTime == secondary.variableTime)) {
                                addInUseGlobalVar(secondary.variableTime)
                                subscribe(location, "variable:${secondary.variableTime}", "variableChangeHandler")
                                logDebug "Subscribed to Hub Variable Change events for secondary variable: ${secondary.variableTime}"
                            } else {
                                logDebug "Secondary schedule uses same Hub Variable as primary; existing subscription reused for ${secondary.variableTime}"
                            }
                        }
                    }
                }
            }
        }
    }

    def refreshSchedule = determineDailyRefreshCron()
    schedule(refreshSchedule.cron, updated) // Daily refresh for sunrise/sunset and Hub Variables
    logDebug "Daily refresh scheduled for ${refreshSchedule.time} using cron ${refreshSchedule.cron}"
}

private Map determineDailyRefreshCron() {
    Set<String> scheduledTimes = getScheduledTimesForConflictCheck()
    logDebug "Scheduled times at 01:00 hour for conflict check: $scheduledTimes"
    String hourStr = "01"

    for (int minute = 0; minute < 60; minute += 1) {
        String minuteStr = String.format("%02d", minute)
        String candidateTime = "${hourStr}:${minuteStr}"
        
        if (!scheduledTimes.contains(candidateTime)) {
            String cron = "0 ${minuteStr} ${hourStr} ? * * *"
            return [cron: cron, time: candidateTime]
        }

        logDebug "Daily refresh conflict detected at ${candidateTime}; checking next 1-minute slot"
    }

    logWarn "Unable to find available time between 01:00 and 01:59 for daily refresh. Defaulting to 01:00. This may result in a race condition where the schedule at 1:00 does not run."
    return [cron: "0 00 01 ? * * *", time: "01:00"]
}

private Set<String> getScheduledTimesForConflictCheck() {
    Set<String> scheduledTimes = [] as Set

    state.devices?.each { deviceId, deviceConfig ->
        deviceConfig?.schedules?.each { scheduleId, schedule ->
            if (schedule && !schedule.pause) {
                boolean added = false
                String cron = schedule.cron

                if (cron && !cron.contains("Sel")) {
                    List<String> cronParts = cron.tokenize(' ')
                    if (cronParts.size() >= 3) {
                        String minute = cronParts[1].padLeft(2, '0')
                        String hour = cronParts[2].padLeft(2, '0')
                        if (hour == "01") {
                            String time = "${hour}:${minute}"
                            scheduledTimes.add(time)
                            added = true
                        }
                    }
                }

                if (!added) {
                    String startTime = getEffectiveTimeConfig(schedule).config.startTime
                    if (startTime && startTime.contains('T')) {
                        try {
                            String time = getTimeFromDateTimeString(startTime)
                            if (time && time != "99:99" && time.startsWith("01:")) {
                                scheduledTimes.add(time)
                            }
                        } catch (Exception ignored) {
                            // Ignore invalid start times
                        }
                    }
                }
            }
        }
    }

    return scheduledTimes
}

// Required handler for when a hub variable is renamed
def renameVariable(oldName, newName) {
    logDebug "renameVariable called - old: $oldName, new: $newName"
    List renamedDevices = getSelectedDevices()
    if (renamedDevices) {
        renamedDevices.each { dev ->
                deviceConfig = state.devices["$dev.id"]
                if (deviceConfig != null) { // Can happen when adding a new device that doesn't yet have a default config
                    zone = deviceConfig.zone
                    deviceConfig.schedules.each { scheduleId, sched ->
                        if (sched != null) {
                            if (sched.variableTime != null && sched.variableTime.equals(oldName)) {
                                sched.variableTime = newName
                            }
                            def secondary = ensureSecondaryTimeConfig(sched)
                            if (secondary.variableTime != null && secondary.variableTime.equals(oldName)) {
                                secondary.variableTime = newName
                            }
                        }
                    }
                }
            }
        }
}

def updated() {  // runs every 'Done' on already installed app
    logDebug "updated called"
    unsubscribe()
    unschedule()  // cancels all (or one) scheduled jobs including runIn, switchHandler, refreshVariables
    removeAllInUseGlobalVar()  // remove all in use global Hub Variables
    refreshVariables()
    buildCron()  // build schedules
    initialize()  // set schedules and subscribes
    if (!state.accessToken) {
        createAccessToken()
    }
}

def installed() {  // only runs once for new app 'Done' or first time open
    logDebug "installed called"
    updated()
}
