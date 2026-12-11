// Schedule Manager test harness - injected into a TEST COPY of the child app by
// build_test_app.py. Never part of the released app.
//
// Endpoints drive the same code paths the UI uses:
//   POST /testButton  {name}               -> appButtonHandler(name) + displayTable(), i.e. clicking a table button
//   POST /testRun     {deviceId, scheduleId} -> switchHandler(), i.e. a schedule firing
//   POST /testReset   {devices: {id: type}} -> one default schedule per selected device; unlisted devices get the inferred type
//   GET  /testState                         -> state.devices
//   GET  /testDevice?deviceId=              -> current attribute values of a selected device
//   POST /testSettings {settings: {name: {value, type}}, clearState: [keys], read: [names]}
//                                           -> app.updateSetting for each (value null removes it), after removing
//                                           the listed state keys; returns those settings and any listed in read,
//                                           plus the hub's modes and current mode
//   POST /testModeChange {mode}             -> handleModeChange() with a simulated mode event (the hub's mode is not changed)
//   POST /testDeviceCommand {deviceId, command, args} -> runs a command on a selected device (e.g. turning a light off mid-fade)
//   GET  /testFades                         -> atomicState.fades (fades in progress)
//   GET  /testTimeWindow                    -> getTimeWindowProblem(), with the hub's current minute of the day
//                                           and today's sunrise/sunset minutes (for building windows around now);
//                                           ?timeInput= also returns the minute the app reads from a saved time value
// The OAuth token is logged as "SMTEST_TOKEN <token>" whenever updated() runs.

// @@MAPPINGS
    path("/testButton") { action: [POST: "testButton"] }
    path("/testRun") { action: [POST: "testRun"] }
    path("/testReset") { action: [POST: "testReset"] }
    path("/testState") { action: [GET: "testState"] }
    path("/testDevice") { action: [GET: "testDevice"] }
    path("/testSettings") { action: [POST: "testSettings"] }
    path("/testModeChange") { action: [POST: "testModeChange"] }
    path("/testDeviceCommand") { action: [POST: "testDeviceCommand"] }
    path("/testFades") { action: [GET: "testFades"] }
    path("/testTimeWindow") { action: [GET: "testTimeWindow"] }

// @@METHODS
def testButton() {
    appButtonHandler(request.JSON?.name?.toString())
    String html = displayTable()
    render contentType: "application/json", data: JsonOutput.toJson([ok: true, htmlLength: html.length()])
}

def testRun() {
    switchHandler([deviceId: request.JSON?.deviceId?.toString(), scheduleId: request.JSON?.scheduleId?.toString()])
    render contentType: "application/json", data: JsonOutput.toJson([ok: true])
}

def testReset() {
    // Every selected device gets one fresh default schedule. Listed devices get the given
    // type; the rest get the type the app infers for a newly selected device.
    Map wanted = request.JSON?.devices ?: [:]
    Map fresh = [:]
    getSelectedDevices().each { dev ->
        String id = dev.id.toString()
        String type = (wanted[id] ?: getInitialCapability(dev)).toString()
        fresh[id] = [zone: 0, capability: type, schedules: [(UUID.randomUUID().toString()): newScheduleFor(type)]]
    }
    state.devices = fresh
    updated()
    render contentType: "application/json", data: JsonOutput.toJson([ok: true, devices: fresh.collectEntries { k, v -> [k, v.capability] }])
}

def testState() {
    render contentType: "application/json", data: JsonOutput.toJson(state.devices)
}

def testDevice() {
    def dev = findSelectedDevice(params.deviceId)
    if (!dev) return render(contentType: "application/json", data: JsonOutput.toJson([error: "device not selected"]))
    Map values = [:]
    dev.supportedAttributes.each { attr -> values[attr.name] = dev.currentValue(attr.name)?.toString() }
    render contentType: "application/json", data: JsonOutput.toJson(values)
}

def testSettings() {
    Map wanted = request.JSON?.settings ?: [:]
    (request.JSON?.clearState ?: []).each { state.remove(it.toString()) }
    wanted.each { name, spec ->
        if (spec?.value == null) app.removeSetting(name.toString())
        else app.updateSetting(name.toString(), [value: spec.value, type: spec.type.toString()])
    }
    if (request.JSON?.updated) updated()
    Map current = [:]
    (wanted.keySet() + (request.JSON?.read ?: [])).each { name -> current[name] = settings[name.toString()]?.toString() }
    render contentType: "application/json", data: JsonOutput.toJson([ok: true, settings: current,
            currentMode: location.mode?.toString(), modes: location.modes*.name])
}

def testModeChange() {
    String before = state.lastMode
    handleModeChange([value: request.JSON?.mode?.toString()])
    render contentType: "application/json", data: JsonOutput.toJson([ok: true, previousMode: before, lastMode: state.lastMode])
}

def testDeviceCommand() {
    def dev = findSelectedDevice(request.JSON?.deviceId)
    if (!dev) return render(contentType: "application/json", data: JsonOutput.toJson([error: "device not selected"]))
    invokeDeviceCommand(dev, request.JSON.command.toString(), (request.JSON.args ?: []) as List)
    render contentType: "application/json", data: JsonOutput.toJson([ok: true])
}

def testFades() {
    render contentType: "application/json", data: JsonOutput.toJson(atomicState.fades ?: [:])
}

def testTimeWindow() {
    Map sun = getSunriseAndSunset()
    render contentType: "application/json", data: JsonOutput.toJson([problem: getTimeWindowProblem(), now: getMinuteOfDay(new Date()),
            sunrise: getMinuteOfDay(sun.sunrise), sunset: getMinuteOfDay(sun.sunset), timeZone: location.timeZone.ID,
            parsed: params.timeInput ? getMinuteOfTimeInput(params.timeInput) : null])
}
