/**
 * SM Test Min Dimmer: a virtual dimmer for Schedule Manager's test harness that behaves like a
 * dimmer or bulb with a minimum level. setLevel() below the minimum (but above 0) turns it on at
 * the minimum and reports that level, as many real devices do. Repeated reports of an unchanged
 * level are not sent again, as Hubitat drops duplicate events.
 */
metadata {
    definition(name: "SM Test Min Dimmer", namespace: "evcallia.smtest", author: "Schedule Manager tests") {
        capability "Actuator"
        capability "Switch"
        capability "SwitchLevel"
        attribute "minLevel", "number"
        command "setMinLevel", [[name: "Minimum level*", type: "NUMBER"]]
    }
}

void installed() {
    sendEvent(name: "minLevel", value: 10)
    sendEvent(name: "switch", value: "off")
    sendEvent(name: "level", value: 50)
}

void setMinLevel(minimum) {
    sendEvent(name: "minLevel", value: minimum as int)
}

void on() {
    sendEvent(name: "switch", value: "on")
}

void off() {
    sendEvent(name: "switch", value: "off")
}

void setLevel(level, duration = null) {
    int requested = level as int
    if (requested <= 0) {
        off()
        return
    }
    int minimum = (device.currentValue("minLevel") ?: 10) as int
    sendEvent(name: "level", value: Math.max(minimum, Math.min(100, requested)), unit: "%")
    on()
}
