// Schedule Manager test harness - injected into a TEST COPY of the child app by
// build_test_app.py. Never part of the released app.
//
// Endpoints drive the same code paths the UI uses:
//   POST /testButton  {name}               -> appButtonHandler(name) + displayTable(), i.e. clicking a table button
//   POST /testRun     {deviceId, scheduleId} -> switchHandler(), i.e. a schedule firing
//   POST /testReset   {devices: {id: type}} -> one default schedule per selected device; unlisted devices get the inferred type
//   GET  /testState                         -> state.devices
//   GET  /testDevice?deviceId=              -> current attribute values of a selected device
// The OAuth token is logged as "SMTEST_TOKEN <token>" whenever updated() runs.

// @@MAPPINGS
    path("/testButton") { action: [POST: "testButton"] }
    path("/testRun") { action: [POST: "testRun"] }
    path("/testReset") { action: [POST: "testReset"] }
    path("/testState") { action: [GET: "testState"] }
    path("/testDevice") { action: [GET: "testDevice"] }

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
