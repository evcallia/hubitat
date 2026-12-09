/**
 * Test driver for the Schedule Manager test harness (see ../README.md).
 * Declares commands covering every parameter shape Schedule Manager must handle.
 * Records every command call (name, args, arg types) as attributes.
 * Deliberately has no Switch/Lock/etc. capability, so Schedule Manager treats it as a
 * device with no supported type (it starts as "Custom").
 */
metadata {
    definition(name: "SM Test Actuator", namespace: "evcallia.smtest", author: "Evan Callia") {
        capability "Actuator"

        attribute "lastCommand", "string"
        attribute "lastArgs", "string"
        attribute "lastArgTypes", "string"
        attribute "callCount", "number"

        command "startClean"
        command "vacuumScene", [[name: "Scene ID*", type: "STRING", description: "Scene to run"]]
        command "setMode", [[name: "Set Mode*", type: "ENUM", description: "Set the alarm mode", constraints: ["Disarmed", "Home", "Away"]]]
        command "setVolume", [[name: "Volume level*", type: "NUMBER", description: "Volume level (0 to 100)", constraints: ["NUMBER"]]]
        command "setBrightness", [[name: "Set LED Brightness*", type: "NUMBER", range: "0..100", description: "Choose a value between 0 and 100"]]
        command "setDecimal", [[name: "Value", type: "DECIMAL", description: "Optional decimal"]]
        command "setFanLevel", [[name: "Level*", type: "ENUM", constraints: ["low": "Low speed", "high": "High speed"]]]
        command "setPayload", [[name: "Payload*", type: "JSON_OBJECT"]]
        command "multi", [[name: "First*", type: "STRING"], [name: "Second", type: "NUMBER"], [name: "Third", type: "ENUM", constraints: ["a", "b"]]]
        // Shared with the Virtual Switch, so a Custom schedule can be copied/linked between them.
        // Declared without the Switch capability and without off(), so the device still starts as Custom.
        command "on"
        // Declares an optional parameter the method doesn't take (common for capability commands like setLevel)
        command "declaredExtra", [[name: "First*", type: "STRING"], [name: "Second", type: "NUMBER"]]
    }
}

def installed() { sendEvent(name: "callCount", value: 0) }
def updated() {}

private String typeOf(v) {
    if (v == null) return "null"
    if (v instanceof Integer) return "Integer"
    if (v instanceof Long) return "Long"
    if (v instanceof BigDecimal) return "BigDecimal"
    if (v instanceof String) return "String"
    if (v instanceof Map) return "Map"
    if (v instanceof List) return "List"
    return "Other"
}

private void record(String name, List args) {
    int count = ((device.currentValue("callCount") ?: 0) as Integer) + 1
    String argText = args.collect { it == null ? "<null>" : "[" + it.toString() + "]" }.join(",")
    String types = args.collect { typeOf(it) }.join(",")
    sendEvent(name: "lastArgs", value: argText ?: "<none>", isStateChange: true)
    sendEvent(name: "lastArgTypes", value: types ?: "<none>", isStateChange: true)
    sendEvent(name: "lastCommand", value: name, isStateChange: true)
    sendEvent(name: "callCount", value: count, isStateChange: true)
    log.info "SMTEST ${device.displayName} ${name}(${argText}) types=${types}"
}

def startClean() { record("startClean", []) }
def vacuumScene(id) { record("vacuumScene", [id]) }
def setMode(m) { record("setMode", [m]) }
def setVolume(v) { record("setVolume", [v]) }
def setBrightness(v) { record("setBrightness", [v]) }
def setDecimal(v = null) { record("setDecimal", [v]) }
def setFanLevel(v) { record("setFanLevel", [v]) }
def setPayload(p) { record("setPayload", [p]) }
def multi(a, b = null, c = null) { record("multi", [a, b, c]) }
def on() { record("on", []) }
def declaredExtra(a) { record("declaredExtra", [a]) }
