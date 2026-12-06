const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const vm = require('node:vm');
const source = readFileSync('src/main/resources/static/app.js', 'utf8');

// Minimal DOM substitute for application behavior checks; not a browser/layout test.
class Node {
  constructor(tag = 'div') { this.tag = tag; this.children = []; this.textContent = ''; this.value = ''; this.events = {}; }
  append(...nodes) { this.children.push(...nodes); }
  replaceChildren(...nodes) { this.children = nodes; }
  setAttribute(name, value) { this[name] = value; }
  addEventListener(name, callback) { this.events[name] = callback; }
}
const sample = { id: 42, shortName: 'EUR', name: 'Euro', country: 'EMU', amount: 1, currMid: 25.1, validFrom: '2026-12-05T00:00:00' };
const tick = () => new Promise(resolve => setImmediate(resolve));
function setup(responses, hash = '') {
  const nodes = new Map();
  const events = {};
  const calls = [];
  const location = { hash };
  const document = { getElementById(id) { if (!nodes.has(id)) nodes.set(id, new Node()); return nodes.get(id); }, createElement(tag) { return new Node(tag); } };
  vm.runInNewContext(source, {
    document, location, window: { addEventListener(name, fn) { events[name] = fn; } }, Intl, Date,
    fetch: async url => { calls.push(url); const next = responses.shift(); return { ok: next.status === undefined, status: next.status, json: async () => next.data }; },
  });
  return { get: id => document.getElementById(id), calls, events, location };
}
function texts(node) { return [node.textContent, ...node.children.flatMap(texts)]; }

test('loads local backend and opens detail by record ID', async () => {
  const app = setup([{ data: [sample] }]);
  await tick();
  assert.deepEqual(app.calls, ['/api/v1/exchange-rates?usedb=true']);
  assert.equal(app.get('rates').children.length, 1);
  app.location.hash = '#/kurz/42';
  app.events.hashchange();
  assert.equal(app.get('list-view').hidden, true);
  assert.ok(texts(app.get('detail')).includes('Euro'));
  assert.ok(texts(app.get('detail')).includes('25,1'));
  app.location.hash = '';
  app.events.hashchange();
  assert.equal(app.get('detail-view').hidden, true);
});

test('API failure shows an error', async () => {
  const app = setup([{ status: 500 }]);
  await tick();
  assert.equal(app.get('error').hidden, false);
  assert.match(app.get('error').textContent, /HTTP 500/);
});

test('direct detail URL works after reload and unknown ID has fallback', async () => {
  const app = setup([{ data: [sample] }], '#/kurz/42');
  await tick();
  assert.ok(texts(app.get('detail')).includes('Euro'));
  app.location.hash = '#/kurz/999';
  app.events.hashchange();
  assert.ok(texts(app.get('detail')).includes('Kurz není dostupný'));
});

test('empty database and malformed response have explicit states', async () => {
  const app = setup([{ data: [] }]);
  await tick();
  assert.equal(app.get('empty').hidden, false);
  const invalid = setup([{ data: {} }]);
  await tick();
  assert.match(invalid.get('error').textContent, /neplatný seznam/);
});

test('external strings are rendered as text', async () => {
  const app = setup([{ data: [{ ...sample, name: '<img src=x onerror=alert(1)>' }] }]);
  await tick();
  assert.ok(texts(app.get('rates')).includes('<img src=x onerror=alert(1)>'));
  assert.equal(app.get('rates').children[0].children[0].children[1].tag, 'small');
});

test('UI has no source switch or search controls', () => {
  const html = readFileSync('src/main/resources/static/index.html', 'utf8');
  assert.doesNotMatch(html, /id="(?:refresh|database|source|search)"/);
  assert.doesNotMatch(source, /fetch\(['"`]https?:/);
});
