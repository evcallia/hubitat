#!/usr/bin/env node
// Drives the custom command popup in jsdom: the real page script (extracted from the
// child app source) runs against the live test-harness instance's API.
//
// Usage: node ui_popup_test.js [path/to/config.json]     (run `npm install` in test/ first)
const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const cfg = JSON.parse(fs.readFileSync(process.argv[2] || path.join(__dirname, '..', 'config.json'), 'utf8'));
const HUB = cfg.hub.replace(/\/$/, '');
const APP = cfg.appId;
const TOKEN = cfg.token;
const [A, B] = cfg.actuators;
const SW = cfg.switch;
const BTN = cfg.button;
const LOCK = cfg.lock;
const DOOR = cfg.door;
const SRC = path.join(__dirname, '..', '..', 'schedule-manager-child.groovy');

// Extract loadScript()'s GString and resolve the Groovy interpolations it uses.
function pageScript() {
  const groovy = fs.readFileSync(SRC, 'utf8');
  const start = groovy.indexOf('String loadScript() {');
  const open = groovy.indexOf('"""', start) + 3;
  const close = groovy.indexOf('"""', open);
  return groovy.slice(open, close)
    .replace(/\$\{app\.id\}/g, String(APP))
    .replace(/\$\{state\.accessToken\}/g, TOKEN)
    .replace(/\\\$\{/g, '${')
    .replace(/\\\\n/g, '\\n')
    .replace(/<script src=[^>]*><\/script>/, '')
    .replace(/<\/?script>/g, '');
}

const results = [];
const check = (name, cond, detail) => {
  results.push([name, !!cond]);
  console.log((cond ? '  PASS ' : '  FAIL ') + name + (cond ? '' : '\n         -> ' + JSON.stringify(detail)));
};
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const url = (p) => `${HUB}/apps/api/${APP}/${p}${p.includes('?') ? '&' : '?'}access_token=${TOKEN}`;
const getJson = async (p) => (await fetch(url(p))).json();
const postJson = async (p, body) => (await fetch(url(p), { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })).json();
async function waitFor(fn, ms = 8000) {
  const t = Date.now();
  while (Date.now() - t < ms) { const v = fn(); if (v) return v; await sleep(100); }
  return null;
}

(async () => {
  // Fixtures: A, B and the virtual switch are Custom; B has a saved map-ENUM command. The switch
  // (the only device here with a type button) has a schedule linked to A, so its type button
  // asks for confirmation before unlinking.
  await postJson('testReset', { devices: { [A]: 'Custom', [B]: 'Custom', [SW]: 'Custom', [BTN]: 'Button', [LOCK]: 'Lock', [DOOR]: 'Door' } });
  const st = await getJson('testState');
  const sidA = Object.keys(st[A].schedules)[0];
  const sidB = Object.keys(st[B].schedules)[0];
  const sidSW = Object.keys(st[SW].schedules)[0];
  await postJson('updateCustomCommand', { deviceId: B, scheduleId: sidB, command: 'setFanLevel', args: ['low'] });
  await postJson('updateCustomCommand', { deviceId: SW, scheduleId: sidSW, command: 'on', args: [] });
  const copied = await postJson('copyScheduleToDevices', { deviceId: SW, scheduleId: sidSW, targetDeviceIds: [A], link: true });
  if (copied.copied !== 1) throw new Error('fixture: linked copy failed ' + JSON.stringify(copied));

  const tableHtml = await (await fetch(url('getScheduleTable'))).text();
  const dom = new JSDOM(`<!doctype html><html><body><div id="schedule-table-wrapper">${tableHtml}</div></body></html>`,
    { url: `${HUB}/installedapp/configure/${APP}`, runScripts: 'dangerously' });
  const { window } = dom;
  const doc = window.document;
  window.fetch = (u, o) => fetch(new URL(u, HUB), o);
  window.alert = (m) => { throw new Error('window.alert called: ' + m); };
  window.eval(pageScript());
  const submit = () => Array.from(doc.querySelectorAll('.popup-btn-primary')).pop().click();
  const tableText = () => doc.getElementById('schedule-table-wrapper').textContent;

  console.log('[popup]');
  check('page script defines customCommandPopup', typeof window.customCommandPopup === 'function');
  const cell = doc.getElementById(`customCommand|${B}|${sidB}`);
  check('command cell rendered as clickable element', !!cell);
  cell.dispatchEvent(new window.MouseEvent('click', { bubbles: true, cancelable: true }));
  const sel = await waitFor(() => doc.querySelector('#customCommandSelect'));
  check('clicking the cell opens the popup', !!sel);
  const options = Array.from(sel.options).map(o => o.value).filter(Boolean);
  check('dropdown lists the device commands', ['setMode', 'vacuumScene', 'setFanLevel', 'multi'].every(n => options.includes(n)), options);
  check('dropdown preselects the saved command', sel.value === 'setFanLevel', sel.value);
  let args = doc.querySelectorAll('.customCommandArg');
  check('saved ENUM value preselected', args.length === 1 && args[0].tagName === 'SELECT' && args[0].value === 'low', args[0] && args[0].value);
  check('map ENUM shows labels', Array.from(args[0].options).map(o => o.text).includes('Low speed'));

  sel.value = 'setMode';
  sel.dispatchEvent(new window.Event('change'));
  args = doc.querySelectorAll('.customCommandArg');
  const modes = Array.from(args[0].options).map(o => o.value);
  check('ENUM param renders select with blank + options', JSON.stringify(modes) === JSON.stringify(['', 'Disarmed', 'Home', 'Away']), modes);
  check('required param marked with *', doc.querySelector('#customCommandParams').innerHTML.includes('*'));

  submit();
  const err = await waitFor(() => { const e = doc.querySelector('#customCommandError'); return e && e.style.display === 'block' ? e : null; });
  check('missing required value shows inline error, popup stays open', err && /required/.test(err.textContent), err && err.textContent);

  args[0].value = 'Away';
  submit();
  check('submit saves and refreshes the table', await waitFor(() => tableText().includes('setMode("Away")')));
  const st2 = await getJson('testState');
  check('saved on the hub', st2[B].schedules[sidB].customCommand === 'setMode' && JSON.stringify(st2[B].schedules[sidB].customArgs) === '["Away"]', st2[B].schedules[sidB]);
  check('popup closes after success', await waitFor(() => !doc.querySelector('.popup-overlay'), 2000) !== null);

  console.log('[inputs]');
  window.customCommandPopup(A, sidA);
  const selA = await waitFor(() => doc.querySelector('#customCommandSelect'));
  selA.value = 'setBrightness';
  selA.dispatchEvent(new window.Event('change'));
  let input = doc.querySelector('.customCommandArg');
  check('NUMBER renders number input with range', input.type === 'number' && input.min === '0' && input.max === '100', [input.type, input.min, input.max]);
  selA.value = 'startClean';
  selA.dispatchEvent(new window.Event('change'));
  check('no-arg command shows no inputs', doc.querySelectorAll('.customCommandArg').length === 0);
  selA.value = 'vacuumScene';
  selA.dispatchEvent(new window.Event('change'));
  input = doc.querySelector('.customCommandArg');
  check('STRING renders text input', input.type === 'text');
  const tricky = `Kitchen "deep" <clean> 'x' `;
  input.value = tricky;
  submit();
  await waitFor(() => !doc.querySelector('.popup-overlay'), 5000);
  const st3 = await getJson('testState');
  check('special characters saved verbatim', JSON.stringify(st3[A].schedules[sidA].customArgs) === JSON.stringify([tricky]), st3[A].schedules[sidA].customArgs);
  const html = doc.getElementById('schedule-table-wrapper').innerHTML;
  check('special characters HTML-escaped in table', !html.includes('<clean>') && html.includes('&lt;clean&gt;'));
  window.customCommandPopup(A, sidA);
  await waitFor(() => doc.querySelector('.customCommandArg'));
  check('special characters round-trip into the popup input', doc.querySelector('.customCommandArg').value === tricky);

  console.log('[confirm]');
  window.hidePopup();  // close the popup left open by the last [inputs] check
  await waitFor(() => !doc.querySelector('.popup-overlay'), 2000);
  const clicked = [];
  window.buttonClick = (el) => clicked.push(el);  // Hubitat's page function; stubbed to record the click
  const typeBtn = Array.from(doc.querySelectorAll('.submitOnChange'))
    .find(el => (el.getAttribute('onclick') || '').includes('confirmButtonClick'));
  check('type button on a linked device uses the popup confirmation', !!typeBtn && !/window\.confirm/.test(typeBtn.getAttribute('onclick')));
  typeBtn.click();
  let overlay = await waitFor(() => doc.querySelector('.popup-overlay'));
  check('confirmation popup explains the unlink', overlay && /unlink 1 linked schedule/.test(overlay.textContent), overlay && overlay.textContent);
  const continueBtn = overlay && overlay.querySelector('.popup-btn-primary');
  // showPopup sets labels with innerText, which jsdom keeps as a plain property instead of rendering
  check('confirmation has a Continue button', continueBtn && (continueBtn.textContent || continueBtn.innerText) === 'Continue', continueBtn && continueBtn.outerHTML);
  overlay.querySelector('.popup-btn-secondary').click();
  await sleep(400);
  check('Cancel does not click the button', clicked.length === 0 && !doc.querySelector('.popup-overlay'));
  typeBtn.click();
  overlay = await waitFor(() => doc.querySelector('.popup-overlay'));
  overlay.querySelector('.popup-btn-primary').click();
  check('Continue clicks the original button', clicked.length === 1 && clicked[0] === typeBtn);

  console.log('[button]');
  const sidBTN = Object.keys(st[BTN].schedules)[0];
  await sleep(400);
  const btnCell = doc.getElementById(`buttonConfig|${BTN}|${sidBTN}`);
  check('button schedule shows a popup link, not dropdowns', !!btnCell && !doc.getElementById(`buttonNumber|${BTN}|${sidBTN}`));
  btnCell.dispatchEvent(new window.MouseEvent('click', { bubbles: true, cancelable: true }));
  const actSel = await waitFor(() => doc.querySelector('#buttonActionSelect'));
  const numSel = doc.querySelector('#buttonNumberSelect');
  check('popup lists the device button actions', actSel && ['doubleTap', 'hold', 'push', 'release'].every(a => Array.from(actSel.options).some(o => o.value === a)),
    actSel && Array.from(actSel.options).map(o => o.value));
  check('popup lists the device button numbers', numSel && numSel.options.length === 5, numSel && numSel.options.length);
  const savedBtn = (await getJson('testState'))[BTN].schedules[sidBTN];  // the table render stores the default action
  check('popup preselects the saved action and number', actSel.value === savedBtn.buttonAction && numSel.value === String(savedBtn.buttonNumber),
    [actSel.value, numSel.value, savedBtn.buttonAction, savedBtn.buttonNumber]);
  actSel.value = 'release';
  numSel.value = '4';
  submit();
  check('submit refreshes the table with the new choice', await waitFor(() => tableText().includes('releasebutton 4')), tableText().slice(0, 300));
  const st4 = await getJson('testState');
  check('button choice saved on the hub', st4[BTN].schedules[sidBTN].buttonAction === 'release' && st4[BTN].schedules[sidBTN].buttonNumber === 4, st4[BTN].schedules[sidBTN]);
  await waitFor(() => !doc.querySelector('.popup-overlay'), 2000);

  console.log('[lock/door]');
  check('table has no inline dropdowns', !doc.querySelector('#schedule-table-wrapper select'));
  for (const [dev, kind, field, from, to] of [[LOCK, 'lock', 'lockAction', 'lock', 'unlock'], [DOOR, 'door', 'doorAction', 'close', 'open']]) {
    const sid = Object.keys(st[dev].schedules)[0];
    const cell = doc.getElementById(`${field}|${dev}|${sid}`);
    check(`${kind}: cell opens a popup`, !!cell && cell.textContent === from, cell && cell.textContent);
    cell.dispatchEvent(new window.MouseEvent('click', { bubbles: true, cancelable: true }));
    const sel = await waitFor(() => doc.querySelector('#actionChoiceSelect'));
    check(`${kind}: popup offers ${from}/${to} with ${from} selected`, sel && sel.value === from &&
      JSON.stringify(Array.from(sel.options).map(o => o.value).sort()) === JSON.stringify([from, to].sort()));
    sel.value = to;
    submit();
    check(`${kind}: submit refreshes the table`, await waitFor(() => {
      const c = doc.getElementById(`${field}|${dev}|${sid}`); return c && c.textContent === to;
    }));
    const saved = (await getJson('testState'))[dev].schedules[sid][field];
    check(`${kind}: saved on the hub`, saved === to, saved);
    await waitFor(() => !doc.querySelector('.popup-overlay'), 2000);
  }

  console.log('[copy skipped]');
  window.copySchedulePopup(B, sidB);
  const swBox = await waitFor(() => doc.querySelector(`.copyTargetCheckbox[value="${SW}"]`));
  check('copy popup offers the switch (Custom) as a target', !!swBox);
  swBox.checked = true;
  submit();
  const skipped = await waitFor(() => Array.from(doc.querySelectorAll('.popup-overlay'))
    .find(o => o.style.display !== 'none' && /does not support/.test(o.textContent)), 8000);
  // B's command is setMode("Away") by now (saved in [popup]); the title is set with innerText, which jsdom doesn't render
  check('skipped targets shown in a popup, not an alert', skipped && /: does not support the 'setMode' command/.test(skipped.textContent) &&
    skipped.querySelector('.popup-title').innerText === 'Some targets were skipped', skipped && skipped.textContent);
  check('skipped popup has only a Close button', skipped && !skipped.querySelector('.popup-btn-primary'));

  const failed = results.filter(r => !r[1]);
  console.log(`\n${results.length - failed.length}/${results.length} passed`);
  process.exit(failed.length ? 1 : 0);
})().catch(e => { console.error(e); process.exit(2); });
