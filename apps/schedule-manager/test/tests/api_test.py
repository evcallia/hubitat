#!/usr/bin/env python3
"""End-to-end API tests for Schedule Manager, run against a test-harness build on a hub.

Every suite resets its fixtures first, so the run is repeatable. Device effects are
read back from the "SM Test Actuator" driver's attributes via /testDevice.

Usage:
  python3 api_test.py [--config ../config.json] [--only meta,exec] [--cron]
"""
import argparse
import datetime
import json
import os
import sys
import threading
import time
import urllib.request
from zoneinfo import ZoneInfo

HERE = os.path.dirname(os.path.abspath(__file__))


class Hub:
    def __init__(self, cfg):
        self.base = f"{cfg['hub'].rstrip('/')}/apps/api/{cfg['appId']}/"
        self.token = cfg["token"]

    def call(self, path, body=None, params=""):
        url = f"{self.base}{path}?access_token={self.token}{params}"
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(url, data=data, method="POST" if body is not None else "GET",
                                     headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            raw = resp.read().decode()
        if not raw:
            return None
        try:
            return json.loads(raw)
        except json.JSONDecodeError:
            return raw

    # Harness helpers
    def state(self):
        return self.call("testState")

    def reset(self, types):
        return self.call("testReset", {"devices": types})

    def button(self, name):
        return self.call("testButton", {"name": name})

    def run(self, dev, sid):
        return self.call("testRun", {"deviceId": dev, "scheduleId": sid})

    def device(self, dev):
        return self.call("testDevice", params=f"&deviceId={dev}")

    def calls(self, dev):
        return int(self.device(dev).get("callCount") or 0)

    def wait_calls(self, dev, count, timeout=10):
        """Device commands run asynchronously; the test driver bumps callCount last."""
        deadline = time.time() + timeout
        while time.time() < deadline:
            if self.calls(dev) >= count:
                return True
            time.sleep(0.25)
        return False

    def wait_attr(self, dev, attr, value, timeout=10):
        deadline = time.time() + timeout
        while time.time() < deadline:
            if self.device(dev).get(attr) == value:
                return True
            time.sleep(0.25)
        return False

    def settings(self, values, updated=False):
        return self.call("testSettings", {"settings": values, "updated": updated})

    def sched(self, dev, index=0):
        return list(self.state()[dev]["schedules"])[index]

    # App endpoints
    def save(self, dev, sid, command, args):
        return self.call("updateCustomCommand", {"deviceId": dev, "scheduleId": sid, "command": command, "args": args})

    def commands(self, dev, sid):
        return self.call("getCustomCommands", params=f"&deviceId={dev}&scheduleId={sid}")

    def set_time(self, dev, sid, hhmm):
        return self.call("updateTime", {"deviceId": dev, "scheduleId": sid, "startTime": hhmm})

    def light(self, dev, sid, **settings):
        return self.call("updateLightSettings", {"deviceId": dev, "scheduleId": sid, **settings})

    def light_settings(self, dev, sid):
        return self.call("getLightSettings", params=f"&deviceId={dev}&scheduleId={sid}")

    def command(self, dev, command, args=None):
        return self.call("testDeviceCommand", {"deviceId": dev, "command": command, "args": args or []})

    def fades(self):
        return self.call("testFades")

    def level(self, dev):
        return int(self.device(dev).get("level") or 0)


class Results:
    def __init__(self):
        self.items = []

    def check(self, name, cond, detail=""):
        self.items.append((name, bool(cond)))
        print(("  PASS " if cond else "  FAIL ") + name + ("" if cond else f"\n         -> {detail}"))

    def failed(self):
        return [n for n, ok in self.items if not ok]


def suite_selection(hub, r, d):
    res = hub.reset({})  # no explicit types: the app infers them as for a newly selected device
    types = res.get("devices", {})
    r.check("device with no supported type starts as Custom", all(types.get(x) == "Custom" for x in d["actuators"]), types)
    r.check("switch-capable device starts as Switch", types.get(d["SW"]) == "Switch", types)
    st = hub.state()
    r.check("inferred Custom schedules default restore off",
            all(s["restore"] is False for x in d["actuators"] for s in st[x]["schedules"].values()))
    r.check("Switch schedules keep restore on", all(s["restore"] is True for s in st[d["SW"]]["schedules"].values()))


def suite_meta(hub, r, d):
    hub.reset(d["custom_fixture"])
    a = d["A"]
    res = hub.commands(a, hub.sched(a))
    r.check("getCustomCommands success", res and res.get("success"), res)
    cmds = {c["name"]: c for c in res["commands"]}
    names = [c["name"] for c in res["commands"]]
    r.check("commands sorted alphabetically", names == sorted(names, key=str.lower), names)
    expected = ["vacuumScene", "setMode", "setVolume", "setBrightness", "setDecimal", "setFanLevel",
                "setPayload", "multi", "startClean"]
    r.check("all driver commands listed", all(n in cmds for n in expected), names)
    sm = cmds["setMode"]["params"][0]
    r.check("'*' stripped from label and marks required", sm["name"] == "Set Mode" and sm["required"] is True, sm)
    r.check("ENUM list constraints become options", [o["value"] for o in sm["options"]] == ["Disarmed", "Home", "Away"], sm)
    sv = cmds["setVolume"]["params"][0]
    r.check("NUMBER junk constraints ['NUMBER'] ignored", sv["type"] == "NUMBER" and sv["options"] == [], sv)
    sb = cmds["setBrightness"]["params"][0]
    r.check("range '0..100' parsed to min/max", sb["min"] == 0 and sb["max"] == 100, sb)
    fl = cmds["setFanLevel"]["params"][0]
    r.check("ENUM map constraints become value/label options",
            sorted(fl["options"], key=lambda o: o["value"]) ==
            [{"value": "high", "label": "High speed"}, {"value": "low", "label": "Low speed"}], fl)
    mp = cmds["multi"]["params"]
    r.check("multi-param command keeps order and required flags",
            [p["required"] for p in mp] == [True, False, False] and [p["type"] for p in mp] == ["STRING", "NUMBER", "ENUM"], mp)
    r.check("no-arg command has no params", cmds["startClean"]["params"] == [], cmds["startClean"])
    r.check("no command selected initially", res["current"]["command"] is None, res["current"])
    bad = hub.commands("999999", "x")
    r.check("unknown device returns error body", isinstance(bad, dict) and bad.get("success") is False, bad)


def suite_validate(hub, r, d):
    hub.reset(d["custom_fixture"])
    a = d["A"]
    sid = hub.sched(a)
    cases = [
        ("unknown command", "doesNotExist", [], "does not support"),
        ("empty command", "", [], "no command"),
        ("missing required STRING", "vacuumScene", [], "required"),
        ("required STRING given as empty", "vacuumScene", [""], "required"),
        ("ENUM value not in options", "setMode", ["Vacation"], "not a valid choice"),
        ("ENUM map label instead of value", "setFanLevel", ["Low speed"], "not a valid choice"),
        ("non-numeric NUMBER", "setVolume", ["loud"], "must be a number"),
        ("NUMBER above range", "setBrightness", ["150"], "at most 100"),
        ("NUMBER below range", "setBrightness", ["-1"], "at least 0"),
        ("too many args", "startClean", ["x"], "accepts 0 parameters"),
        ("invalid JSON", "setPayload", ["{not json"], "valid JSON"),
    ]
    for name, cmd, args, expect in cases:
        res = hub.save(a, sid, cmd, args)
        r.check(f"rejects {name}", isinstance(res, dict) and res.get("success") is False and expect in (res.get("error") or ""), res)
    sc = hub.state()[a]["schedules"][sid]
    r.check("rejected saves leave the schedule unchanged", sc["customCommand"] is None and sc["customArgs"] == [], sc)


def suite_save(hub, r, d):
    hub.reset(d["custom_fixture"])
    a, b, c, dd, sw = d["A"], d["B"], d["C"], d["D"], d["SW"]
    sa, sb, sc = hub.sched(a), hub.sched(b), hub.sched(c)
    res = hub.save(a, sa, "vacuumScene", ["10052069 "])
    r.check("STRING saved, display quoted", res.get("success") and res.get("display") == 'vacuumScene("10052069 ")', res)
    r.check("STRING trailing space preserved", hub.state()[a]["schedules"][sa]["customArgs"] == ["10052069 "])
    res = hub.save(b, sb, "setMode", ["Home"])
    r.check("ENUM saved", res.get("success") and res.get("display") == 'setMode("Home")', res)
    res = hub.save(c, sc, "setBrightness", ["75"])
    r.check("NUMBER display unquoted", res.get("success") and res.get("display") == "setBrightness(75)", res)
    r.check("getCustomCommands returns saved command",
            hub.commands(b, sb)["current"] == {"command": "setMode", "args": ["Home"]})
    sd = hub.sched(dd)
    res = hub.save(dd, sd, "multi", ["x", "5", "b"])
    r.check("multi-param saved", res.get("success") and res.get("display") == 'multi("x", 5, "b")', res)
    html = hub.call("getScheduleTable")
    r.check("table shows escaped command text", "vacuumScene(&quot;10052069 &quot;)" in html)
    r.check("table offers Custom type for a Switch device", f"setCapabilityCustom|{sw}" in html)
    r.check("table wires the command popup", "customCommandPopup(" in html)
    r.check("Custom rows have no level button", f"desiredLevel|{a}|" not in html)
    r.check("each selected device rendered once", all(html.count(f"/device/edit/{x}'") == 1 for x in d["actuators"] + [sw]))
    # Type toggle through the real button path
    ssw = hub.sched(sw)
    hub.button(f"setCapabilityCustom|{sw}")
    st = hub.state()[sw]
    r.check("type toggle Switch -> Custom", st["capability"] == "Custom", st["capability"])
    r.check("toggling to Custom turns restore off", st["schedules"][ssw]["restore"] is False, st["schedules"][ssw])
    r.check("new run on a Custom device defaults restore off",
            (hub.button(f"addNew|{a}") or True) and all(s["restore"] is False for s in hub.state()[a]["schedules"].values()))


def expect_device(hub, r, dev, command, args, types, label):
    st = hub.device(dev)
    ok = st.get("lastCommand") == command and st.get("lastArgs") == args and st.get("lastArgTypes") == types
    r.check(label, ok, {k: st.get(k) for k in ("lastCommand", "lastArgs", "lastArgTypes")})


def suite_exec(hub, r, d):
    hub.reset({**d["custom_fixture"], d["D"]: "Custom", d["SW"]: "Custom"})
    rounds = [
        {d["A"]: ("vacuumScene", ["10052069 "], "[10052069 ]", "String"),
         d["B"]: ("setMode", ["Home"], "[Home]", "String"),
         d["C"]: ("setBrightness", ["75"], "[75]", "Integer"),
         d["D"]: ("multi", ["x", "5", "b"], "[x],[5],[b]", "String,Integer,String")},
        {d["A"]: ("setDecimal", ["2.5"], "[2.5]", "BigDecimal"),
         d["B"]: ("setVolume", ["50.0"], "[50]", "Integer"),
         d["C"]: ("setPayload", ['{"a":1,"b":"x"}'], "[{a=1, b=x}]", "Map"),
         d["D"]: ("multi", ["y"], "[y],<null>,<null>", "String,null,null")},
        {d["A"]: ("startClean", [], "<none>", "<none>"),
         d["B"]: ("setFanLevel", ["high"], "[high]", "String"),
         d["C"]: ("setDecimal", [""], "<null>", "null"),
         d["D"]: ("setVolume", ["3000000000"], "[3000000000]", "Long")},  # beyond Integer range
        {d["D"]: ("setBrightness", ["101"], None, None)},  # outside declared range: rejected, never runs
    ]
    for i, rnd in enumerate(rounds, 1):
        for dev, (cmd, args, exp_args, exp_types) in rnd.items():
            sid = hub.sched(dev)
            res = hub.save(dev, sid, cmd, args)
            if exp_args is None:
                r.check(f"round {i}: {cmd}{args} rejected before running", res.get("success") is False, res)
                continue
            before = hub.calls(dev)
            hub.run(dev, sid)
            hub.wait_calls(dev, before + 1)
            expect_device(hub, r, dev, cmd, exp_args, exp_types, f"round {i}: {cmd}{args} -> {exp_args} ({exp_types})")
    # A stock virtual switch driven as a Custom device
    sw = d["SW"]
    sid = hub.sched(sw)
    hub.save(sw, sid, "on", [])
    hub.run(sw, sid)
    r.check("virtual switch as Custom: on()", hub.wait_attr(sw, "switch", "on"))
    hub.save(sw, sid, "off", [])
    hub.run(sw, sid)
    r.check("virtual switch as Custom: off()", hub.wait_attr(sw, "switch", "off"))


def suite_copy(hub, r, d):
    a, b, c, sw = d["A"], d["B"], d["C"], d["SW"]
    hub.reset({**d["custom_fixture"], sw: "Custom"})
    sb = hub.sched(b)
    hub.save(b, sb, "setFanLevel", ["high"])
    targets = hub.call("getCopyTargetDevices", params=f"&deviceId={b}")
    r.check("copy targets are the other Custom devices", set(targets) == {a, c, d["D"], sw}, targets)
    res = hub.call("copyScheduleToDevices", {"deviceId": b, "scheduleId": sb, "targetDeviceIds": [c, sw], "link": True})
    skipped = {x["deviceId"]: x["reason"] for x in res.get("skipped", [])}
    r.check("copy to same driver succeeds", res.get("copied") == 1, res)
    r.check("device without the command is skipped with reason", "does not support the 'setFanLevel' command" in skipped.get(sw, ""), skipped)
    linked = [s for s in hub.state()[c]["schedules"].values() if s.get("linkGroup")]
    r.check("linked copy carries command and args", len(linked) == 1 and linked[0]["customCommand"] == "setFanLevel" and linked[0]["customArgs"] == ["high"], linked)
    hub.save(b, sb, "setFanLevel", ["low"])
    linked = [s for s in hub.state()[c]["schedules"].values() if s.get("linkGroup")]
    r.check("editing source mirrors to linked copy", linked and linked[0]["customArgs"] == ["low"], linked)
    res = hub.call("copyScheduleToDevices", {"deviceId": b, "scheduleId": sb, "targetDeviceIds": [c], "link": True})
    r.check("re-linking same target refused as duplicate", res.get("copied") == 0 and "already has this linked schedule" in json.dumps(res), res)
    res = hub.call("copyScheduleToDevices", {"deviceId": "999", "scheduleId": "x", "targetDeviceIds": [c], "link": False})
    r.check("unknown source returns error body", isinstance(res, dict) and res.get("success") is False, res)


def suite_typerestore(hub, r, d):
    """A type change that passes through Custom keeps each schedule's restore choice."""
    sw = d["SW"]
    hub.reset({**d["custom_fixture"], sw: "Switch"})
    s = hub.sched(sw)
    restore = lambda: hub.state()[sw]["schedules"][s]
    r.check("Switch schedule starts with restore on", restore().get("restore") is True, restore())
    hub.button(f"setCapabilityCustom|{sw}")
    r.check("changing to Custom turns restore off", restore().get("restore") is False, restore())
    hub.button(f"setCapabilitySwitch|{sw}")
    r.check("changing back from Custom puts restore back on", restore().get("restore") is True and "restoreBeforeCustom" not in restore(), restore())
    hub.button(f"setCapabilityCustom|{sw}")
    hub.button(f"restoreToggle|{sw}|{s}")  # explicitly on
    hub.button(f"restoreToggle|{sw}|{s}")  # explicitly off
    hub.button(f"setCapabilitySwitch|{sw}")
    r.check("a restore choice made while Custom is kept after leaving Custom", restore().get("restore") is False, restore())


def suite_linkvalidate(hub, r, d):
    """Changing a linked Custom schedule's command checks every linked device first."""
    a, sw = d["A"], d["SW"]
    hub.reset({**d["custom_fixture"], sw: "Custom"})
    sa = hub.sched(a)
    hub.save(a, sa, "on", [])
    res = hub.call("copyScheduleToDevices", {"deviceId": a, "scheduleId": sa, "targetDeviceIds": [sw], "link": True})
    r.check("actuator and switch linked on on()", res.get("copied") == 1, res)
    res = hub.save(a, sa, "startClean", [])
    r.check("a command a linked device lacks is refused", res.get("success") is False and "startClean" in res.get("error", ""), res)
    linked = [x for x in hub.state()[sw]["schedules"].values() if x.get("linkGroup")]
    r.check("the linked schedule keeps its command", linked and linked[0].get("customCommand") == "on", linked)
    r.check("the edited schedule keeps its command", hub.state()[a]["schedules"][sa].get("customCommand") == "on")


def suite_optionalargs(hub, r, d):
    """Blank trailing optional parameters are left out of the call (as Hubitat's own apps call setLevel(level)).
    The command is sent with fewer arguments, so drivers whose method has no default for them can't run it."""
    a = d["A"]
    hub.reset(d["custom_fixture"])
    s = hub.sched(a)
    hub.save(a, s, "declaredExtra", ["x", ""])
    before = hub.calls(a)
    hub.run(a, s)
    r.check("blank optional parameter is left out (method takes fewer than declared)",
            hub.wait_calls(a, before + 1) and hub.device(a).get("lastArgs") == "[x]", hub.device(a))


def suite_buttonvalidate(hub, r, d):
    """Only known button actions are saved (the action is written into the table's onclick)."""
    bt = d["BTN"]
    hub.reset(d["custom_fixture"])
    sb = hub.sched(bt)
    hub.call("updateButtonConfig", {"deviceId": bt, "scheduleId": sb, "buttonAction": "push", "buttonNumber": 1})
    hub.call("updateButtonConfig", {"deviceId": bt, "scheduleId": sb, "buttonAction": 'x",alert(1),"'})
    action = hub.state()[bt]["schedules"][sb].get("buttonAction")
    r.check("unknown button action is not saved", action == "push", action)


def suite_restore(hub, r, d):
    a, b = d["A"], d["B"]
    hub.reset(d["custom_fixture"])
    sa, sb = hub.sched(a), hub.sched(b)
    hub.save(a, sa, "startClean", [])
    hub.save(b, sb, "setMode", ["Away"])
    hub.set_time(a, sa, "00:01")
    hub.set_time(b, sb, "00:01")
    hub.button("updateButton")
    hub.button(f"restoreToggle|{a}|{sa}")  # A: restore on; B keeps the Custom default (off)
    before_a, before_b = hub.calls(a), hub.calls(b)
    hub.button("restoreStateButton")
    r.check("restore runs command when restore is on", hub.wait_calls(a, before_a + 1) and hub.device(a).get("lastCommand") == "startClean")
    time.sleep(2)  # give a wrongly-restored command time to land before asserting it did not
    r.check("restore skips Custom schedule with default restore off", hub.calls(b) == before_b)


def suite_regression(hub, r, d):
    sw = d["SW"]
    hub.reset({**d["custom_fixture"], sw: "Switch"})
    sid = hub.sched(sw)
    hub.run(sw, sid)
    r.check("Switch type: desiredState on", hub.wait_attr(sw, "switch", "on"))
    hub.button(f"desiredState|{sw}|{sid}")
    hub.run(sw, sid)
    r.check("Switch type: desiredState off", hub.wait_attr(sw, "switch", "off"))


def suite_mode(hub, r, d):
    """Mode restriction with simulated mode events: the hub's real mode is never changed."""
    a, b, sw = d["A"], d["B"], d["SW"]
    hub.reset(d["custom_fixture"])
    sa, sb, ssw = hub.sched(a), hub.sched(b), hub.sched(sw)
    hub.save(a, sa, "startClean", [])
    hub.save(b, sb, "setMode", ["Away"])
    for dev, sid in ((a, sa), (b, sb), (sw, ssw)):
        hub.set_time(dev, sid, "00:01")
    hub.button("updateButton")
    hub.button(f"restoreToggle|{a}|{sa}")  # A: restore on; B keeps the Custom default (off); Switch default on

    hub.run(sw, ssw)  # Switch schedule turns it on, so turning off is observable
    hub.wait_attr(sw, "switch", "on")
    dim = d["DIM"]
    sdim = hub.sched(dim)
    hub.light(dim, sdim, level=90, fadeEnabled=True, fadeStartLevel=10, fadeDuration=300)
    hub.run(dim, sdim)  # a long fade that the change to an unselected mode must stop

    info = hub.settings({"modeBool": {"value": True, "type": "bool"}})
    current = info["currentMode"]
    others = [m for m in info["modes"] if m != current]
    if not others:
        r.check("hub has a second mode to treat as selected", False, info["modes"])
        return
    try:
        # Current mode NOT selected
        hub.settings({"mode": {"value": [others[0]], "type": "mode"},
                      "turnOffUnselectedModesBool": {"value": True, "type": "bool"},
                      "restoreAfterModeChangeBool": {"value": True, "type": "bool"}}, updated=True)
        before_a, before_b = hub.calls(a), hub.calls(b)
        hub.run(a, sa)
        time.sleep(2)
        r.check("unselected mode: Custom schedule does not run", hub.calls(a) == before_a)

        hub.call("testModeChange", {"mode": current})  # simulated change into the unselected mode
        hub.wait_attr(sw, "switch", "off")
        r.check("unselected mode: Switch device turned off (existing behavior)", hub.device(sw).get("switch") == "off")
        r.check("unselected mode: running fade stopped and dimmer turned off", dim not in (hub.fades() or {}) and
                hub.wait_attr(dim, "switch", "off"), [hub.fades(), hub.device(dim)])
        time.sleep(2)
        r.check("unselected mode: Custom devices left alone", hub.calls(a) == before_a and hub.calls(b) == before_b)

        # Current mode selected
        hub.settings({"mode": {"value": [current], "type": "mode"}}, updated=True)
        hub.run(a, sa)
        r.check("selected mode: Custom schedule runs", hub.wait_calls(a, before_a + 1))
        before_a = hub.calls(a)
        hub.call("testModeChange", {"mode": current})  # simulated change into a selected mode -> restore
        r.check("mode change restore: Custom with restore on runs", hub.wait_calls(a, before_a + 1))
        r.check("mode change restore: Switch restored on (existing behavior)", hub.wait_attr(sw, "switch", "on"))
        time.sleep(2)
        r.check("mode change restore: Custom with restore off skipped", hub.calls(b) == before_b)

        # A Custom device that HAS off() must still be left alone in an unselected mode
        hub.reset({**d["custom_fixture"], sw: "Custom"})
        ssw = hub.sched(sw)
        hub.save(sw, ssw, "on", [])
        hub.run(sw, ssw)
        r.check("selected mode: switch configured as Custom turned on", hub.wait_attr(sw, "switch", "on"))
        hub.settings({"mode": {"value": [others[0]], "type": "mode"}}, updated=True)
        hub.call("testModeChange", {"mode": current})
        time.sleep(3)
        r.check("unselected mode: Custom device with off() is not turned off", hub.device(sw).get("switch") == "on")
    finally:
        hub.settings({"modeBool": {"value": False, "type": "bool"},
                      "turnOffUnselectedModesBool": {"value": False, "type": "bool"},
                      "restoreAfterModeChangeBool": {"value": False, "type": "bool"},
                      "mode": {"value": None}}, updated=True)


def suite_modefrom(hub, r, d):
    """'Only restore when coming from an unselected mode': simulated mode events, the hub's mode is never changed."""
    sw = d["SW"]
    hub.reset(d["custom_fixture"])
    s = hub.sched(sw)  # Switch schedule, desired "on", restore on by default
    hub.set_time(sw, s, "00:01")
    hub.button("updateButton")

    def force_off():
        # Run the schedule as "off", then set it back to "on" without running, so a restore is observable.
        # The run needs the mode restriction off (the hub's real mode is the unselected one). Settings are
        # changed without updated(), which would re-record the hub's real mode as the previous mode.
        hub.settings({"modeBool": {"value": False, "type": "bool"}})
        hub.button(f"desiredState|{sw}|{s}")
        hub.run(sw, s)
        r.check("switch turned off for the next step", hub.wait_attr(sw, "switch", "off"))
        hub.button(f"desiredState|{sw}|{s}")
        hub.settings({"modeBool": {"value": True, "type": "bool"}})

    def change_to(m):
        hub.call("testModeChange", {"mode": m})
        time.sleep(3)
        return hub.device(sw).get("switch")

    info = hub.settings({"modeBool": {"value": True, "type": "bool"}})
    unselected = info["currentMode"]  # updated() records the hub's real mode as the previous mode
    others = [m for m in info["modes"] if m != unselected]
    if len(others) < 2:
        r.check("hub has two other modes to treat as selected", False, info["modes"])
        return
    m1, m2 = others[0], others[1]
    try:
        hub.settings({"mode": {"value": [m1, m2], "type": "mode"},
                      "restoreAfterModeChangeBool": {"value": True, "type": "bool"},
                      "restoreOnlyFromUnselectedModeBool": {"value": True, "type": "bool"}}, updated=True)
        force_off()
        r.check(f"option on: {unselected} (unselected) -> {m1} restores", change_to(m1) == "on")
        force_off()
        r.check(f"option on: {m1} -> {m2} (both selected) does not restore", change_to(m2) == "off")
        change_to(unselected)
        r.check(f"option on: {m2} -> {unselected} -> {m1} restores again", change_to(m1) == "on")

        hub.settings({"restoreOnlyFromUnselectedModeBool": {"value": False, "type": "bool"}}, updated=True)
        change_to(m1)  # previous mode is now selected
        force_off()
        r.check(f"option off: {m1} -> {m2} restores (existing behavior)", change_to(m2) == "on")
    finally:
        hub.settings({"modeBool": {"value": False, "type": "bool"},
                      "restoreAfterModeChangeBool": {"value": False, "type": "bool"},
                      "restoreOnlyFromUnselectedModeBool": {"value": False, "type": "bool"},
                      "mode": {"value": None}}, updated=True)


def suite_button(hub, r, d):
    """Button type: the table opens a popup instead of inline dropdowns; saving and running are unchanged."""
    bt = d["BTN"]
    types = hub.reset(d["custom_fixture"]).get("devices", {})
    r.check("virtual button starts as Button", types.get(bt) == "Button", types)
    sid = hub.sched(bt)
    html = hub.call("getScheduleTable")
    r.check("table shows a popup link for the button action", f"buttonConfig|{bt}|{sid}" in html and "buttonConfigPopup(" in html)
    r.check("table no longer has inline button dropdowns", f"buttonNumber|{bt}|{sid}" not in html and f"buttonAction|{bt}|{sid}" not in html)
    hub.call("updateButtonConfig", {"deviceId": bt, "scheduleId": sid, "buttonAction": "push", "buttonNumber": "2"})
    hub.run(bt, sid)
    r.check("schedule pushes button 2", hub.wait_attr(bt, "pushed", "2"), hub.device(bt))
    res = hub.call("updateButtonConfig", {"deviceId": bt, "scheduleId": sid, "buttonAction": "hold", "buttonNumber": "3"})
    r.check("updateButtonConfig saves action and number", res.get("success") and
            hub.state()[bt]["schedules"][sid]["buttonAction"] == "hold" and hub.state()[bt]["schedules"][sid]["buttonNumber"] == 3,
            hub.state()[bt]["schedules"][sid])
    hub.run(bt, sid)
    r.check("saved schedule holds button 3", hub.wait_attr(bt, "held", "3"), hub.device(bt))
    html = hub.call("getScheduleTable")
    r.check("table shows the saved action and number", "hold<br>button 3" in html)


def suite_lockdoor(hub, r, d):
    """Lock and Door types: the table opens a popup instead of an inline dropdown; saving and running are unchanged."""
    lk, dr = d["LOCK"], d["DOOR"]
    types = hub.reset(d["custom_fixture"]).get("devices", {})
    r.check("virtual lock starts as Lock", types.get(lk) == "Lock", types)
    sl, sd = hub.sched(lk), hub.sched(dr)
    html = hub.call("getScheduleTable")
    r.check("lock and door cells open popups", f"lockAction|{lk}|{sl}" in html and f"doorAction|{dr}|{sd}" in html and
            "actionChoicePopup(" in html)
    r.check("table has no inline dropdowns", "<select" not in html)
    for dev, sid, endpoint, field, value, attr, expected in (
            (lk, sl, "updateLockAction", "lockAction", "unlock", "lock", "unlocked"),
            (lk, sl, "updateLockAction", "lockAction", "lock", "lock", "locked"),
            (dr, sd, "updateDoorAction", "doorAction", "open", "door", "open"),
            (dr, sd, "updateDoorAction", "doorAction", "close", "door", "closed")):
        hub.call(endpoint, {"deviceId": dev, "scheduleId": sid, field: value})
        r.check(f"{field} '{value}' saved", hub.state()[dev]["schedules"][sid][field] == value)
        hub.run(dev, sid)
        r.check(f"schedule runs {value}()", hub.wait_attr(dev, attr, expected), hub.device(dev).get(attr))
    hub.call("updateLockAction", {"deviceId": lk, "scheduleId": sl, "lockAction": "bogus"})
    r.check("invalid lock action ignored", hub.state()[lk]["schedules"][sl]["lockAction"] == "lock")


def suite_light(hub, r, d):
    """Dimmer schedules: level, color temperature and color are set in the light settings popup."""
    rgbw, dim, ct = d["RGBW"], d["DIM"], d["CT"]
    types = hub.reset(d["custom_fixture"]).get("devices", {})
    r.check("color, CT and plain dimmers start as Dimmer", all(types.get(x) == "Dimmer" for x in (rgbw, dim, ct)), types)
    s_rgbw, s_dim, s_ct = hub.sched(rgbw), hub.sched(dim), hub.sched(ct)
    sup = lambda dev, sid: hub.light_settings(dev, sid)["supports"]
    r.check("RGBW light supports CT and color", sup(rgbw, s_rgbw) == {"ct": True, "color": True}, sup(rgbw, s_rgbw))
    r.check("CT light supports only CT", sup(ct, s_ct) == {"ct": True, "color": False}, sup(ct, s_ct))
    r.check("plain dimmer supports neither", sup(dim, s_dim) == {"ct": False, "color": False}, sup(dim, s_dim))
    defaults = hub.light_settings(dim, s_dim)["settings"]
    r.check("new schedule: level 100, no color, no fade",
            defaults["level"] == 100 and defaults["colorMode"] == "none" and defaults["fadeEnabled"] is False, defaults)

    cases = [
        ("level above 100", dict(level=101), "Level must be"),
        ("non-numeric level", dict(level="bright"), "Level must be"),
        ("fractional level", dict(level="50.5"), "Level must be"),
        ("unknown color option", dict(level=50, colorMode="hsv"), "Unknown color option"),
        ("CT below range", dict(level=50, colorMode="ct", colorTemperature=500), "Color temperature must be"),
        ("CT missing", dict(level=50, colorMode="ct", colorTemperature=""), "Color temperature must be"),
        ("bad hex color", dict(level=50, colorMode="rgb", colorHex="red"), "hex color"),
        ("fade without duration", dict(level=50, fadeEnabled=True, fadeDuration=""), "Fade duration"),
        ("fade too short", dict(level=50, fadeEnabled=True, fadeDuration=5), "Fade duration"),
        ("fade too long", dict(level=50, fadeEnabled=True, fadeDuration=90000), "Fade duration"),
        ("fade start above 100", dict(level=50, fadeEnabled=True, fadeDuration=60, fadeStartLevel=120), "Fade start level"),
    ]
    for name, body, expect in cases:
        res = hub.light(rgbw, s_rgbw, **body)
        r.check(f"rejects {name}", isinstance(res, dict) and res.get("success") is False and expect in (res.get("error") or ""), res)
    res = hub.light(ct, s_ct, level=50, colorMode="rgb", colorHex="#0000FF")
    r.check("rejects color on a CT-only light", res.get("success") is False and "does not support color" in res.get("error", ""), res)
    res = hub.light(dim, s_dim, level=50, colorMode="ct", colorTemperature=2700)
    r.check("rejects CT on a plain dimmer", res.get("success") is False and "does not support color temperature" in res.get("error", ""), res)
    r.check("rejected saves leave the schedule unchanged", hub.state()[rgbw]["schedules"][s_rgbw]["desiredLevel"] == 100)

    # Color temperature
    res = hub.light(ct, s_ct, level=40, colorMode="ct", colorTemperature="2700")
    r.check("CT saved", res.get("success") is True, res)
    hub.command(ct, "off")
    hub.run(ct, s_ct)
    r.check("CT schedule sets color temperature", hub.wait_attr(ct, "colorTemperature", "2700"), hub.device(ct))
    r.check("CT schedule sets level and turns on", hub.wait_attr(ct, "level", "40") and hub.wait_attr(ct, "switch", "on"), hub.device(ct))
    # Level 1 is sent as setLevel then setColorTemperature (Hue's driver ignores 1 in the combined command)
    hub.light(ct, s_ct, level=1, colorMode="ct", colorTemperature=3000)
    hub.command(ct, "off")
    hub.run(ct, s_ct)
    r.check("CT schedule at level 1 sets both", hub.wait_attr(ct, "colorTemperature", "3000") and hub.wait_attr(ct, "level", "1")
            and hub.wait_attr(ct, "switch", "on"), hub.device(ct))

    # Color: blue is hue 67 (Hubitat's 0-100 scale), saturation 100; the level comes from the schedule
    res = hub.light(rgbw, s_rgbw, level=30, colorMode="rgb", colorHex="#0000ff")
    r.check("color saved (hex upper-cased)", res.get("success") and hub.state()[rgbw]["schedules"][s_rgbw]["colorHex"] == "#0000FF",
            hub.state()[rgbw]["schedules"][s_rgbw])
    hub.run(rgbw, s_rgbw)
    r.check("color schedule sets hue/saturation/level", hub.wait_attr(rgbw, "hue", "67") and hub.wait_attr(rgbw, "saturation", "100")
            and hub.wait_attr(rgbw, "level", "30"), hub.device(rgbw))
    hub.light(rgbw, s_rgbw, level=80, colorMode="rgb", colorHex="#FF8080")
    hub.run(rgbw, s_rgbw)
    r.check("pastel color: hue 0, saturation 50", hub.wait_attr(rgbw, "hue", "0") and hub.wait_attr(rgbw, "saturation", "50")
            and hub.wait_attr(rgbw, "level", "80"), hub.device(rgbw))
    hub.light(rgbw, s_rgbw, level=55, colorMode="ct", colorTemperature=4000)
    hub.run(rgbw, s_rgbw)
    r.check("RGBW light with CT schedule switches to CT", hub.wait_attr(rgbw, "colorTemperature", "4000")
            and hub.wait_attr(rgbw, "colorMode", "CT") and hub.wait_attr(rgbw, "level", "55"), hub.device(rgbw))
    st = hub.state()[rgbw]["schedules"][s_rgbw]
    r.check("switching to CT keeps the last color for the popup", st["colorHex"] == "#FF8080" and st["colorMode"] == "ct", st)
    hub.light(rgbw, s_rgbw, level=65, colorMode="none")
    hub.command(rgbw, "setColorTemperature", [3000])
    hub.wait_attr(rgbw, "colorTemperature", "3000")
    hub.run(rgbw, s_rgbw)
    r.check("'Don't change' color sets only the level", hub.wait_attr(rgbw, "level", "65") and hub.device(rgbw).get("colorTemperature") == "3000",
            hub.device(rgbw))

    # Plain dimmer still works as before
    hub.light(dim, s_dim, level=35)
    hub.run(dim, s_dim)
    r.check("plain dimmer schedule sets level", hub.wait_attr(dim, "level", "35") and hub.wait_attr(dim, "switch", "on"), hub.device(dim))
    hub.button(f"desiredState|{dim}|{s_dim}")
    hub.run(dim, s_dim)
    r.check("dimmer 'off' schedule turns off", hub.wait_attr(dim, "switch", "off"), hub.device(dim))

    # Table shows the popup link with the color details under the level
    hub.light(ct, s_ct, level=40, colorMode="ct", colorTemperature=2700, fadeEnabled=True, fadeDuration=1800, fadeStartLevel=5)
    hub.light(rgbw, s_rgbw, level=30, colorMode="rgb", colorHex="#00FF00")
    html = hub.call("getScheduleTable")
    r.check("table: dimmer cell opens the light popup", f"lightSettings|{ct}|{s_ct}" in html and "lightSettingsPopup(" in html)
    r.check("table: no old level popup for dimmers", f"desiredLevel|{ct}|" not in html)
    r.check("table: shows color temperature", "2700K" in html)
    r.check("table: shows fade start and length", "fade from 5 30 min" in html)
    r.check("table: shows a color swatch", "background:#00FF00" in html)
    r.check("table: off schedules hide the level cell", f"lightSettings|{dim}|{s_dim}" not in html)

    # Restore applies color and level
    hub.reset(d["custom_fixture"])
    s_ct = hub.sched(ct)
    hub.light(ct, s_ct, level=22, colorMode="ct", colorTemperature=6000)
    hub.set_time(ct, s_ct, "00:01")
    hub.button("updateButton")
    hub.command(ct, "setColorTemperature", [3000])
    hub.command(ct, "setLevel", [90])
    hub.wait_attr(ct, "level", "90")
    hub.button("restoreStateButton")
    r.check("restore applies color temperature and level", hub.wait_attr(ct, "colorTemperature", "6000") and hub.wait_attr(ct, "level", "22"),
            hub.device(ct))


def suite_fade(hub, r, d):
    """Dimmer fades: the app steps the level from the start level to the schedule's level over the duration."""
    rgbw, dim, ct = d["RGBW"], d["DIM"], d["CT"]
    hub.reset(d["custom_fixture"])
    s_dim, s_ct, s_rgbw = hub.sched(dim), hub.sched(ct), hub.sched(rgbw)

    # Fade up from a fixed start level
    hub.light(dim, s_dim, level=60, fadeEnabled=True, fadeStartLevel=10, fadeDuration=20)
    hub.command(dim, "off")
    hub.wait_attr(dim, "switch", "off")
    start = time.time()
    hub.run(dim, s_dim)
    r.check("fade starts at the start level", hub.wait_attr(dim, "level", "10", timeout=4), hub.device(dim))
    r.check("fade is recorded as running", dim in (hub.fades() or {}), hub.fades())
    seen = []
    while time.time() - start < 26:
        seen.append(hub.level(dim))
        if seen[-1] == 60 and dim not in (hub.fades() or {}):
            break
        time.sleep(1)
    middle = [v for v in seen if 10 < v < 60]
    r.check("fade passes through intermediate levels", len(set(middle)) >= 3, seen)
    r.check("fade levels never go down while fading up", all(b >= a for a, b in zip(seen, seen[1:])), seen)
    r.check("fade ends at the schedule's level", seen and seen[-1] == 60, seen)
    elapsed = time.time() - start
    r.check("fade takes about the configured time", 17 <= elapsed <= 26, elapsed)
    r.check("finished fade is removed", dim not in (hub.fades() or {}), hub.fades())

    # Fade down to 0 from the current level turns the light off at the end
    hub.light(dim, s_dim, level=0, fadeEnabled=True, fadeStartLevel="", fadeDuration=12)
    hub.run(dim, s_dim)
    time.sleep(6)
    mid = hub.level(dim)
    r.check("fade from current level (60) goes down", 0 < mid < 60, mid)
    r.check("fade to 0 turns the light off", hub.wait_attr(dim, "switch", "off", timeout=15), hub.device(dim))

    # Fade from current level when the light is off starts from 0, and turning it off stops the fade
    hub.light(dim, s_dim, level=100, fadeEnabled=True, fadeStartLevel="", fadeDuration=60)
    hub.run(dim, s_dim)
    r.check("fade from an off light turns it on at a low level", hub.wait_attr(dim, "switch", "on", timeout=8) and hub.level(dim) < 20,
            hub.device(dim))
    time.sleep(5)
    hub.command(dim, "off")
    time.sleep(8)
    r.check("turning the light off stops the fade", dim not in (hub.fades() or {}) and hub.device(dim).get("switch") == "off",
            [hub.fades(), hub.device(dim)])

    # Another schedule for the device takes over from a running fade
    hub.run(dim, s_dim)
    hub.wait_attr(dim, "switch", "on", timeout=8)
    hub.button(f"addNew|{dim}")
    s2 = [x for x in hub.state()[dim]["schedules"] if x != s_dim][0]
    hub.light(dim, s2, level=45)
    hub.run(dim, s2)
    time.sleep(6)
    r.check("a new run replaces the fade", dim not in (hub.fades() or {}) and hub.level(dim) == 45, [hub.fades(), hub.device(dim)])

    # Changing the level during a fade stops it (e.g. fading up from 0, at 15, set to 25)
    hub.light(dim, s_dim, level=90, fadeEnabled=True, fadeStartLevel=10, fadeDuration=60)
    hub.run(dim, s_dim)
    time.sleep(8)
    at = hub.level(dim)
    hub.command(dim, "setLevel", [at + 15])
    time.sleep(7)
    r.check("setting a higher level during a fade stops it", dim not in (hub.fades() or {}) and hub.level(dim) == at + 15,
            [at, hub.fades(), hub.device(dim)])

    # ... and so does setting a level back along the fade's path
    hub.light(dim, s_dim, level=90, fadeEnabled=True, fadeStartLevel=10, fadeDuration=60)
    hub.run(dim, s_dim)
    time.sleep(12)
    hub.command(dim, "setLevel", [12])
    time.sleep(7)
    r.check("setting a lower level during a fade up stops it", dim not in (hub.fades() or {}) and hub.level(dim) == 12,
            [hub.fades(), hub.device(dim)])

    # The fade's own level reports don't stop it (fast steps: ~5 levels every 3 seconds)
    hub.light(dim, s_dim, level=100, fadeEnabled=True, fadeStartLevel=0, fadeDuration=40)
    hub.command(dim, "off")
    hub.wait_attr(dim, "switch", "off")
    hub.run(dim, s_dim)
    time.sleep(20)
    r.check("a fast fade is not stopped by its own level reports", dim in (hub.fades() or {}), [hub.fades(), hub.device(dim)])
    r.check("a fast fade reaches its level", hub.wait_attr(dim, "level", "100", timeout=30), hub.device(dim))

    # Skip the fade if the light is already on / off
    res = hub.light(dim, s_dim, level=80, fadeEnabled=True, fadeStartLevel=0, fadeDuration=30, fadeSkipIf="sometimes")
    r.check("unknown skip option is refused", res.get("success") is False and "skip" in res.get("error", ""), res)
    hub.light(dim, s_dim, level=80, fadeEnabled=True, fadeStartLevel=0, fadeDuration=30, fadeSkipIf="on")
    r.check("skip option is saved", hub.light_settings(dim, s_dim)["settings"].get("fadeSkipIf") == "on", hub.light_settings(dim, s_dim))
    hub.command(dim, "setLevel", [35])
    hub.wait_attr(dim, "level", "35")
    hub.run(dim, s_dim)
    time.sleep(5)
    r.check("skip if on: a light that is on is left alone", dim not in (hub.fades() or {}) and hub.level(dim) == 35 and
            hub.device(dim).get("switch") == "on", [hub.fades(), hub.device(dim)])
    hub.command(dim, "off")
    hub.wait_attr(dim, "switch", "off")
    hub.run(dim, s_dim)
    r.check("skip if on: a light that is off fades", hub.wait_attr(dim, "switch", "on", timeout=8) and dim in (hub.fades() or {}),
            [hub.fades(), hub.device(dim)])
    hub.command(dim, "off")
    hub.wait_attr(dim, "switch", "off")
    time.sleep(5)
    r.check("turning the light off just after the fade turned it on stops the fade", dim not in (hub.fades() or {}) and
            hub.device(dim).get("switch") == "off", [hub.fades(), hub.device(dim)])
    hub.light(dim, s_dim, level=0, fadeEnabled=True, fadeStartLevel="", fadeDuration=30, fadeSkipIf="off")
    hub.run(dim, s_dim)
    time.sleep(5)
    r.check("skip if off: a light that is off stays off", dim not in (hub.fades() or {}) and hub.device(dim).get("switch") == "off",
            [hub.fades(), hub.device(dim)])
    # A schedule whose fade is skipped leaves a fade already running on the light alone
    hub.light(dim, s_dim, level=90, fadeEnabled=True, fadeStartLevel=10, fadeDuration=60, fadeSkipIf="none")
    hub.run(dim, s_dim)
    hub.wait_attr(dim, "switch", "on", timeout=5)
    hub.button(f"addNew|{dim}")
    s_skip = [x for x in hub.state()[dim]["schedules"] if x != s_dim][0]
    hub.light(dim, s_skip, level=50, fadeEnabled=True, fadeStartLevel=0, fadeDuration=30, fadeSkipIf="on")
    hub.run(dim, s_skip)
    time.sleep(4)
    r.check("a skipped fade leaves a running fade alone", dim in (hub.fades() or {}) and hub.fades()[dim]["to"] == 90,
            [hub.fades(), hub.device(dim)])
    hub.command(dim, "off")
    hub.wait_attr(dim, "switch", "off")
    time.sleep(1)
    hub.light(dim, s_dim, level=0, fadeEnabled=True, fadeStartLevel="", fadeDuration=30, fadeSkipIf="off")
    hub.light(dim, s_dim, level=45, fadeEnabled=False, fadeSkipIf="on")
    r.check("turning the fade off keeps the skip option", hub.light_settings(dim, s_dim)["settings"].get("fadeSkipIf") == "off")
    hub.run(dim, s_dim)
    r.check("skip option only affects fades", hub.wait_attr(dim, "level", "45", timeout=8) and hub.device(dim).get("switch") == "on",
            hub.device(dim))

    # A fade keeps going after the app is updated (updated() unschedules every job)
    hub.light(dim, s_dim, level=50, fadeEnabled=True, fadeStartLevel=20, fadeDuration=15)
    hub.run(dim, s_dim)
    time.sleep(3)
    hub.button("updateButton")
    r.check("fade survives an app update", hub.wait_attr(dim, "level", "50", timeout=20), hub.device(dim))

    # Color is applied with the first step; a fade from 0 applies it once the light turns on
    hub.light(ct, s_ct, level=40, colorMode="ct", colorTemperature=2200, fadeEnabled=True, fadeStartLevel=0, fadeDuration=10)
    hub.command(ct, "setColorTemperature", [5000])
    hub.command(ct, "off")
    hub.wait_attr(ct, "switch", "off")
    hub.run(ct, s_ct)
    r.check("CT fade sets the color temperature", hub.wait_attr(ct, "colorTemperature", "2200", timeout=10), hub.device(ct))
    r.check("CT fade reaches its level", hub.wait_attr(ct, "level", "40", timeout=15), hub.device(ct))
    hub.light(rgbw, s_rgbw, level=70, colorMode="rgb", colorHex="#0000FF", fadeEnabled=True, fadeStartLevel=10, fadeDuration=10)
    hub.command(rgbw, "setLevel", [100])
    hub.wait_attr(rgbw, "level", "100")
    hub.run(rgbw, s_rgbw)
    low = None
    deadline = time.time() + 4
    while time.time() < deadline and low is None:
        low = hub.level(rgbw) if hub.level(rgbw) < 70 else None
        time.sleep(0.25)
    r.check("color fade sets the color at the start level", hub.wait_attr(rgbw, "hue", "67", timeout=4) and low is not None and low <= 25,
            [low, hub.device(rgbw)])
    r.check("color fade reaches its level", hub.wait_attr(rgbw, "level", "70", timeout=15), hub.device(rgbw))

    # Restore skips the fade and goes straight to the level
    hub.reset(d["custom_fixture"])
    s_dim = hub.sched(dim)
    hub.light(dim, s_dim, level=33, fadeEnabled=True, fadeStartLevel=1, fadeDuration=600)
    hub.set_time(dim, s_dim, "00:01")
    hub.button("updateButton")
    hub.button("restoreStateButton")
    r.check("restore of a fade schedule sets the final level at once", hub.wait_attr(dim, "level", "33", timeout=5), hub.device(dim))
    r.check("restore does not start a fade", dim not in (hub.fades() or {}), hub.fades())

    # Two lights fading at once, started at the same moment (like linked schedules at one time)
    hub.reset(d["custom_fixture"])
    s_dim, s_ct = hub.sched(dim), hub.sched(ct)
    hub.light(dim, s_dim, level=30, fadeEnabled=True, fadeStartLevel=60, fadeDuration=10)
    hub.light(ct, s_ct, level=90, fadeEnabled=True, fadeStartLevel=40, fadeDuration=10)
    threads = [threading.Thread(target=hub.run, args=(dev, sid)) for dev, sid in ((dim, s_dim), (ct, s_ct))]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    r.check("fades started at the same moment are both recorded", {dim, ct} <= set(hub.fades() or {}), hub.fades())
    r.check("two fades run together", hub.wait_attr(dim, "level", "30", timeout=16) and hub.wait_attr(ct, "level", "90", timeout=5),
            [hub.device(dim), hub.device(ct)])

    # A restore skipped by "Don't run if value is less" leaves the fade running
    hub.reset(d["custom_fixture"])
    s_dim = hub.sched(dim)
    hub.light(dim, s_dim, level=80, fadeEnabled=True, fadeStartLevel=10, fadeDuration=60)
    hub.set_time(dim, s_dim, "00:01")
    hub.settings({"onlyRunWhenNotAlreadySetBool": {"value": True, "type": "bool"}})
    try:
        hub.button(f"toggleSkipComparison|{dim}|{s_dim}")
        hub.button(f"toggleSkipComparison|{dim}|{s_dim}")
        r.check("comparison set to less", hub.state()[dim]["schedules"][s_dim].get("skipComparison") == "less", hub.state()[dim])
        hub.button("updateButton")
        hub.command(dim, "off")  # "less" skips runs only for a light that is on
        hub.wait_attr(dim, "switch", "off")
        hub.run(dim, s_dim)
        time.sleep(8)
        r.check("fade started (light was off)", dim in (hub.fades() or {}), hub.fades())
        hub.button("restoreStateButton")
        time.sleep(4)
        r.check("a skipped restore leaves the fade running", dim in (hub.fades() or {}) and hub.level(dim) < 80, [hub.fades(), hub.device(dim)])
    finally:
        hub.settings({"onlyRunWhenNotAlreadySetBool": {"value": False, "type": "bool"}}, updated=True)
        hub.command(dim, "off")

    # A dimmer with a minimum level (setLevel(1..9) reports 10): its reports don't stop a fade up or down
    mind = d["MIN"]
    s_min = hub.sched(mind)
    hub.command(mind, "setMinLevel", [10])
    hub.command(mind, "off")
    hub.wait_attr(mind, "switch", "off")
    hub.light(mind, s_min, level=30, fadeEnabled=True, fadeStartLevel=0, fadeDuration=45)
    hub.run(mind, s_min)
    time.sleep(15)
    r.check("min-level light: reports of its minimum don't stop a fade up", mind in (hub.fades() or {}) and 10 <= hub.level(mind) <= 12,
            [hub.fades(), hub.device(mind)])
    r.check("min-level light: fade up reaches its level", hub.wait_attr(mind, "level", "30", timeout=45), hub.device(mind))
    time.sleep(3)
    hub.light(mind, s_min, level=0, fadeEnabled=True, fadeStartLevel="", fadeDuration=40)
    hub.run(mind, s_min)
    r.check("min-level light: fade down turns it off at the end", hub.wait_attr(mind, "switch", "off", timeout=50) and
            mind not in (hub.fades() or {}), [hub.fades(), hub.device(mind)])


def suite_activation(hub, r, d):
    """Activation switches: every selected switch must be in its chosen state (an on/off toggle per switch)."""
    a, sw, ct = d["A"], d["SW"], d["CT"]
    hub.reset(d["custom_fixture"])
    sa = hub.sched(a)
    hub.save(a, sa, "startClean", [])
    on_sw, on_ct = f"activationSwitchOn_{sw}", f"activationSwitchOn_{ct}"

    def runs(label, expected):
        before = hub.calls(a)
        hub.run(a, sa)
        if expected:
            r.check(label, hub.wait_calls(a, before + 1))
        else:
            time.sleep(3)
            r.check(label, hub.calls(a) == before)

    def set_switches(sw_state, ct_state=None):
        hub.command(sw, sw_state)
        hub.wait_attr(sw, "switch", sw_state)
        if ct_state:
            hub.command(ct, ct_state)
            hub.wait_attr(ct, "switch", ct_state)

    def toggles():
        return hub.call("testSettings", {"settings": {}, "read": [on_sw, on_ct]})["settings"]

    try:
        # A 3.8.0 install: one switch (a single device) with its state in the old enum
        hub.call("testSettings", {"settings": {
            "switchActivationBool": {"value": True, "type": "bool"},
            "activationSwitch": {"value": sw, "type": "capability.switch"},
            "activationSwitchOnOff": {"value": "off", "type": "enum"},
            on_sw: {"value": None}, on_ct: {"value": None}},
            "clearState": ["activationSwitchesMigrated"]})
        set_switches("off")
        runs("3.8.0 setting (one switch, must be off), switch off: runs", True)
        r.check("3.8.0 setting copied to the switch's toggle", toggles().get(on_sw) == "false", toggles())
        set_switches("on")
        runs("3.8.0 setting, switch on: skipped", False)

        # Several switches, each with its own state, like 'Override is off AND Morning Swim is on'
        hub.settings({"activationSwitch": {"value": [sw, ct], "type": "capability.switch"},
                      on_sw: {"value": False, "type": "bool"}, on_ct: {"value": True, "type": "bool"}}, updated=True)
        set_switches("off", "on")
        runs("two switches, both set: runs", True)
        set_switches("off", "off")
        runs("two switches, second not set: skipped", False)
        set_switches("on", "on")
        runs("two switches, first not set: skipped", False)

        # A switch without a toggle value needs to be on (the toggle's default), even with the old enum still saved
        hub.settings({on_ct: {"value": None}}, updated=True)
        set_switches("off", "on")
        runs("switch without a toggle value: must be on (on: runs)", True)
        set_switches("off", "off")
        runs("switch without a toggle value: must be on (off: skipped)", False)

        # Deselecting a switch drops its toggle when saved; only the remaining switch counts
        hub.settings({on_ct: {"value": True, "type": "bool"}}, updated=False)
        hub.settings({"activationSwitch": {"value": [sw], "type": "capability.switch"}}, updated=True)
        r.check("deselected switch's toggle removed", toggles().get(on_ct) is None, toggles())
        set_switches("off", "off")
        runs("switch removed: only the remaining one counts", True)

        # Option on with no switches selected: nothing runs
        hub.settings({"activationSwitch": {"value": None}}, updated=True)
        runs("no switch selected: skipped", False)
    finally:
        hub.call("testSettings", {"settings": {
            "switchActivationBool": {"value": False, "type": "bool"},
            "activationSwitch": {"value": None}, "activationSwitchOnOff": {"value": None},
            on_sw: {"value": None}, on_ct: {"value": None}}, "updated": True})


def suite_timewindow(hub, r, d):
    """Time window: schedules (and restores) only run between two times; each end a time or sunrise/sunset + offset."""
    a = d["A"]
    hub.reset(d["custom_fixture"])
    sa = hub.sched(a)
    hub.save(a, sa, "startClean", [])
    info = hub.call("testTimeWindow")
    tz = ZoneInfo(info["timeZone"])
    sun = {"Sunrise": info["sunrise"], "Sunset": info["sunset"]}

    def at(minute):
        """A time input value for today at this minute of the day (hub time zone)."""
        minute %= 1440
        t = datetime.datetime.now(tz).replace(hour=minute // 60, minute=minute % 60, second=0, microsecond=0)
        return {"value": t.strftime("%Y-%m-%dT%H:%M:%S.000%z"), "type": "time"}

    def window(start, end):
        """Each end is minutes from now, or ("Sunrise"|"Sunset", minutes from now) to use a sun time with an offset.
        Waits out the end of a minute first, so the minute can't change before the run that follows."""
        while datetime.datetime.now(tz).second >= 40:
            time.sleep(1)
        now = hub.call("testTimeWindow")["now"]
        values = {"timeWindowBool": {"value": True, "type": "bool"}}
        for name, spec in (("timeWindowStart", start), ("timeWindowEnd", end)):
            if isinstance(spec, tuple):
                values[name + "Type"] = {"value": spec[0], "type": "enum"}
                values[name + "Offset"] = {"value": now + spec[1] - sun[spec[0]], "type": "number"}
                values[name] = {"value": None}
            else:
                values[name + "Type"] = {"value": "Time", "type": "enum"}
                values[name] = at(now + spec)
                values[name + "Offset"] = {"value": None}
        hub.settings(values, updated=True)

    def runs(label, expected):
        before = hub.calls(a)
        hub.run(a, sa)
        if expected:
            ok = hub.wait_calls(a, before + 1)
        else:
            time.sleep(3)
            ok = hub.calls(a) == before
        r.check(label, ok, hub.call("testTimeWindow"))

    try:
        window(-60, 60)
        r.check("inside a time window: no problem reported", hub.call("testTimeWindow")["problem"] is None, hub.call("testTimeWindow"))
        runs("inside the window: runs", True)
        window(60, 120)
        problem = hub.call("testTimeWindow")["problem"]
        r.check("outside the window: problem names the window", bool(problem) and "is outside" in problem, problem)
        runs("outside the window: skipped", False)
        # Overnight-style windows: the end is before the start
        window(120, 60)
        runs("window ending before it starts covers now (wraps midnight): runs", True)
        window(60, -60)
        runs("wrapping window that excludes now: skipped", False)
        window(0, 0)
        runs("same start and end: all day", True)
        window(0, 60)
        runs("start minute is included: runs", True)
        window(1, 60)
        runs("a minute before the start: skipped", False)
        window(-60, 0)
        runs("end minute is not included: skipped", False)

        # Sunrise/sunset ends with offsets
        window(("Sunrise", -30), ("Sunset", 30))
        runs("sunrise/sunset with offsets around now: runs", True)
        window(("Sunrise", 30), ("Sunset", 90))
        runs("sunrise/sunset window starting after now: skipped", False)

        # Missing end: treated as not set (logged), so nothing runs
        hub.settings({"timeWindowEndType": {"value": "Time", "type": "enum"}, "timeWindowEnd": {"value": None}}, updated=True)
        runs("window without an end time: skipped", False)

        # A time saved on the other side of a daylight saving change keeps its clock time. (The hub converts a value
        # to the current offset when it is saved, so a stale offset can't be planted through settings: test the reader.)
        import urllib.parse
        for raw, minute in (("2026-07-10T05:00:00.000-0700", 300), ("2026-01-10T05:00:00.000-0800", 300),
                            ("2026-07-10T23:45:00.000+0000", 1425)):
            parsed = hub.call("testTimeWindow", params="&timeInput=" + urllib.parse.quote(raw))["parsed"]
            r.check(f"saved time {raw} is read as its clock time", parsed == minute, parsed)

        # Restore after a mode change: only inside the window, and only from a run that was inside it
        def hhmm(minute):
            minute %= 1440
            return f"{minute // 60:02d}:{minute % 60:02d}"

        cur = hub.call("testTimeWindow")["now"]
        hub.set_time(a, sa, hhmm(cur - 30))
        hub.button("updateButton")
        hub.button(f"restoreToggle|{a}|{sa}")
        current = hub.settings({"modeBool": {"value": True, "type": "bool"}})["currentMode"]
        hub.settings({"mode": {"value": [current], "type": "mode"},
                      "restoreAfterModeChangeBool": {"value": True, "type": "bool"}}, updated=True)
        window(60, 120)
        before = hub.calls(a)
        hub.call("testModeChange", {"mode": current})
        time.sleep(3)
        r.check("mode-change restore outside the window: skipped", hub.calls(a) == before)
        window(-60, 60)
        hub.call("testModeChange", {"mode": current})
        r.check("mode-change restore inside the window: restores the run from inside it", hub.wait_calls(a, before + 1))
        cur = hub.call("testTimeWindow")["now"]
        hub.set_time(a, sa, hhmm(cur - 90))
        hub.button("updateButton")
        window(-60, 60)
        before = hub.calls(a)
        hub.call("testModeChange", {"mode": current})
        time.sleep(3)
        r.check("restore ignores a schedule whose last run was outside the window", hub.calls(a) == before)

        # Option off: no restriction, whatever the window says
        hub.settings({"modeBool": {"value": False, "type": "bool"}, "restoreAfterModeChangeBool": {"value": False, "type": "bool"}})
        window(60, 120)
        hub.settings({"timeWindowBool": {"value": False, "type": "bool"}}, updated=True)
        runs("option off: runs", True)
    finally:
        hub.settings({"timeWindowBool": {"value": False, "type": "bool"}, "modeBool": {"value": False, "type": "bool"},
                      "mode": {"value": None}, "restoreAfterModeChangeBool": {"value": False, "type": "bool"},
                      **{n: {"value": None} for n in ("timeWindowStartType", "timeWindowStart", "timeWindowStartOffset",
                                                      "timeWindowEndType", "timeWindowEnd", "timeWindowEndOffset")}},
                     updated=True)


def suite_lightcopy(hub, r, d):
    """Copying and linking dimmer schedules checks that targets support the color setting."""
    rgbw, dim, ct = d["RGBW"], d["DIM"], d["CT"]
    hub.reset(d["custom_fixture"])
    s_ct = hub.sched(ct)
    hub.light(ct, s_ct, level=40, colorMode="ct", colorTemperature=2700, fadeEnabled=True, fadeDuration=300)
    targets = hub.call("getCopyTargetDevices", params=f"&deviceId={ct}")
    r.check("copy targets are the other dimmers", set(targets) == {rgbw, dim, d["MIN"]}, targets)
    res = hub.call("copyScheduleToDevices", {"deviceId": ct, "scheduleId": s_ct, "targetDeviceIds": [rgbw, dim], "link": True})
    skipped = {x["deviceId"]: x["reason"] for x in res.get("skipped", [])}
    r.check("CT schedule copies to a color light", res.get("copied") == 1, res)
    r.check("plain dimmer skipped: no color temperature", skipped.get(dim) == "does not support color temperature", skipped)
    linked = [s for s in hub.state()[rgbw]["schedules"].values() if s.get("linkGroup")]
    r.check("linked copy carries color and fade", linked and linked[0]["colorTemperature"] == 2700 and linked[0]["fadeDuration"] == 300, linked)
    s_linked = [k for k, v in hub.state()[rgbw]["schedules"].items() if v.get("linkGroup")][0]
    res = hub.light(rgbw, s_linked, level=40, colorMode="rgb", colorHex="#FF0000")
    r.check("color a linked CT-only light can't show is refused", res.get("success") is False and "SMTEST CT Light does not support color" in res.get("error", ""), res)
    res = hub.light(ct, s_ct, level=75, colorMode="ct", colorTemperature=5000)
    linked = [s for s in hub.state()[rgbw]["schedules"].values() if s.get("linkGroup")]
    r.check("editing light settings mirrors to linked copy", res.get("success") and linked[0]["desiredLevel"] == 75 and linked[0]["colorTemperature"] == 5000, linked)


def suite_cron(hub, r, d, tz):
    dd = d["D"]
    hub.reset({**d["custom_fixture"], dd: "Custom"})
    sid = hub.sched(dd)
    hub.save(dd, sid, "setBrightness", ["42"])
    before = hub.calls(dd)
    run_at = datetime.datetime.now(ZoneInfo(tz)) + datetime.timedelta(minutes=2)
    hub.set_time(dd, sid, run_at.strftime("%H:%M"))
    hub.button("updateButton")
    print(f"  ... waiting for real schedule at {run_at.strftime('%H:%M')} {tz}")
    deadline = time.time() + 200
    while time.time() < deadline and hub.calls(dd) == before:
        time.sleep(5)
    hub.wait_calls(dd, before + 1)
    expect_device(hub, r, dd, "setBrightness", "[42]", "Integer", "hub scheduler fires custom command")


SUITES = ["selection", "meta", "validate", "save", "exec", "copy", "linkvalidate", "restore", "typerestore", "mode", "modefrom", "button", "buttonvalidate", "optionalargs", "lockdoor", "regression", "light", "lightcopy", "fade", "activation", "timewindow"]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--config", default=os.path.join(HERE, "..", "config.json"))
    parser.add_argument("--only", help="comma-separated suites: " + ",".join(SUITES + ["cron"]))
    parser.add_argument("--cron", action="store_true", help="also wait for a real scheduled run (~2-3 min)")
    args = parser.parse_args()
    cfg = json.load(open(args.config))
    hub = Hub(cfg)
    a, b, c, dd = cfg["actuators"]
    d = {"A": a, "B": b, "C": c, "D": dd, "SW": cfg["switch"], "BTN": cfg["button"], "LOCK": cfg["lock"], "DOOR": cfg["door"], "actuators": [a, b, c, dd],
         "RGBW": cfg["rgbw"], "DIM": cfg["dimmer"], "CT": cfg["ct"], "MIN": cfg["mindim"]}
    # The virtual garage door also has PushableButton, so it would be inferred as Button: pin it to Door
    d["custom_fixture"] = {a: "Custom", b: "Custom", c: "Custom", dd: "Custom", cfg["switch"]: "Switch", cfg["door"]: "Door",
                           cfg["rgbw"]: "Dimmer", cfg["dimmer"]: "Dimmer", cfg["ct"]: "Dimmer", cfg["mindim"]: "Dimmer"}

    selected = args.only.split(",") if args.only else SUITES + (["cron"] if args.cron else [])
    r = Results()
    for name in selected:
        print(f"[{name}]")
        if name == "cron":
            suite_cron(hub, r, d, cfg.get("timeZone", "America/Los_Angeles"))
        else:
            globals()[f"suite_{name}"](hub, r, d)
    failed = r.failed()
    print(f"\n{len(r.items) - len(failed)}/{len(r.items)} passed")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
