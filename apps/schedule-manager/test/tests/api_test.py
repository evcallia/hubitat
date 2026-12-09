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


SUITES = ["selection", "meta", "validate", "save", "exec", "copy", "linkvalidate", "restore", "typerestore", "mode", "modefrom", "button", "buttonvalidate", "optionalargs", "lockdoor", "regression"]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--config", default=os.path.join(HERE, "..", "config.json"))
    parser.add_argument("--only", help="comma-separated suites: " + ",".join(SUITES + ["cron"]))
    parser.add_argument("--cron", action="store_true", help="also wait for a real scheduled run (~2-3 min)")
    args = parser.parse_args()
    cfg = json.load(open(args.config))
    hub = Hub(cfg)
    a, b, c, dd = cfg["actuators"]
    d = {"A": a, "B": b, "C": c, "D": dd, "SW": cfg["switch"], "BTN": cfg["button"], "LOCK": cfg["lock"], "DOOR": cfg["door"], "actuators": [a, b, c, dd]}
    # The virtual garage door also has PushableButton, so it would be inferred as Button: pin it to Door
    d["custom_fixture"] = {a: "Custom", b: "Custom", c: "Custom", dd: "Custom", cfg["switch"]: "Switch", cfg["door"]: "Door"}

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
