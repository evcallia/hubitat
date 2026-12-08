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
  // Fixtures: A and B are Custom; B has a saved map-ENUM command
  await postJson('testReset', { devices: { [A]: 'Custom', [B]: 'Custom' } });
  const st = await getJson('testState');
  const sidA = Object.keys(st[A].schedules)[0];
  const sidB = Object.keys(st[B].schedules)[0];
  await postJson('updateCustomCommand', { deviceId: B, scheduleId: sidB, command: 'setFanLevel', args: ['low'] });

  const tableHtml = await (await fetch(url('getScheduleTable'))).text();
  const dom = new JSDOM(`<!doctype html><html><body><div id="schedule-table-wrapper">${tableHtml}</div></body></html>`,
    { url: `${HUB}/installedapp/configure/${APP}`, runScripts: 'dangerously' });
  const { window } = dom;
  const doc = window.document;
  window.fetch = (u, o) => fetch(new URL(u, HUB), o);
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

  const failed = results.filter(r => !r[1]);
  console.log(`\n${results.length - failed.length}/${results.length} passed`);
  process.exit(failed.length ? 1 : 0);
})().catch(e => { console.error(e); process.exit(2); });
