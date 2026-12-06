'use strict';

const $ = id => document.getElementById(id);
let rates = [];
let loading = false;
let loaded = false;
const numberFormat = new Intl.NumberFormat('cs-CZ', { maximumFractionDigits: 6 });
const dateFormat = new Intl.DateTimeFormat('cs-CZ', { dateStyle: 'medium', timeStyle: 'short' });
const numeric = value => typeof value === 'number' && Number.isFinite(value) ? numberFormat.format(value) : '—';
const date = value => {
  if (!value) return '—';
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? String(value) : dateFormat.format(parsed);
};
function element(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (className) node.className = className;
  return node;
}
function renderList() {
  $('rates').replaceChildren();
  for (const rate of rates) {
    const row = element('tr');
    const currency = element('td');
    currency.append(element('strong', rate.shortName ?? '—'), element('small', rate.name ?? ''));
    row.append(currency);
    for (const value of [numeric(rate.amount), numeric(rate.currBuy), numeric(rate.currSell), numeric(rate.currMid), date(rate.validFrom)]) row.append(element('td', value));
    const cell = element('td');
    const link = element('a', 'Zobrazit');
    link.href = `#/kurz/${encodeURIComponent(String(rate.id))}`;
    link.setAttribute('aria-label', `Detail ${rate.shortName ?? 'měny'} z ${date(rate.validFrom)}, záznam ${rate.id}`);
    cell.append(link);
    row.append(cell);
    $('rates').append(row);
  }
  $('count').textContent = `${rates.length} záznamů`;
  $('empty').hidden = !loaded || rates.length > 0;
  $('empty').textContent = 'Nejsou k dispozici žádné uložené kurzy.';
}
function card(title, entries) {
  const box = element('div', undefined, 'card');
  const list = element('dl');
  for (const [label, value] of entries) {
    const row = element('div');
    row.append(element('dt', label), element('dd', value ?? '—'));
    list.append(row);
  }
  box.append(element('h3', title), list);
  return box;
}
function renderRoute() {
  const match = /^#\/kurz\/([^/]+)$/.exec(location.hash);
  const isDetail = Boolean(match);
  $('list-view').hidden = isDetail;
  $('detail-view').hidden = !isDetail;
  document.title = 'Kurzovní lístky';
  if (!isDetail) { renderList(); return; }
  const rate = rates.find(item => encodeURIComponent(String(item.id)) === match[1]);
  $('detail').replaceChildren();
  if (!rate) {
    const heading = element('h2', loading ? 'Načítání detailu…' : 'Kurz není dostupný');
    heading.id = 'detail-title';
    $('detail').append(heading, element('p', loading ? 'Čekáme na seznam kurzů.' : 'Záznam není v načteném seznamu. Vraťte se na seznam.'));
    return;
  }
  document.title = `${rate.shortName ?? 'Měna'} · Kurzovní lístky`;
  const heading = element('div', undefined, 'detail-heading');
  const title = element('h2', rate.name ?? rate.shortName ?? 'Detail kurzu');
  title.id = 'detail-title';
  const description = element('div');
  description.append(title, element('p', `${rate.country ?? '—'} · Platnost od ${date(rate.validFrom)}`));
  heading.append(element('span', rate.shortName ?? '—', 'currency-code'), description);
  const grid = element('div', undefined, 'detail-grid');
  grid.append(
    card('Devizy · bezhotovostní', [['Nákup', numeric(rate.currBuy)], ['Prodej', numeric(rate.currSell)], ['Střed', numeric(rate.currMid)]]),
    card('Valuty · hotovostní', [['Nákup', numeric(rate.valBuy)], ['Prodej', numeric(rate.valSell)], ['Střed', numeric(rate.valMid)]]),
    card('Referenční hodnoty', [['ČNB střed', numeric(rate.cnbMid)], ['ECB střed', numeric(rate.ecbMid)], ['Změna (move)', numeric(rate.move)]]),
    card('Informace o záznamu', [['Množství měny', numeric(rate.amount)], ['Verze', numeric(rate.version)], ['ID záznamu', String(rate.id)]])
  );
  $('detail').append(heading, element('p', `Nákup, prodej a střed v CZK za ${numeric(rate.amount)} ${rate.shortName ?? ''}.`, 'muted'), grid);
}
async function loadRates() {
  if (loading) return;
  loading = true;
  $('error').hidden = true;
  $('status').textContent = 'Načítám kurzy…';
  $('list-view').setAttribute('aria-busy', 'true');
  renderRoute();
  try {
    const response = await fetch('/api/v1/exchange-rates?usedb=true', { headers: { Accept: 'application/json' } });
    if (!response.ok) throw new Error(`Kurzy se nepodařilo načíst (HTTP ${response.status}). Zkuste obnovit stránku.`);
    const data = await response.json();
    if (!Array.isArray(data) || data.some(item => !item || typeof item !== 'object' || item.id == null)) throw new Error('Server vrátil neplatný seznam kurzů.');
    rates = data;
    loaded = true;
    $('status').textContent = `Načteno ${rates.length} záznamů.`;
  } catch (error) {
    $('error').textContent = error instanceof TypeError ? 'Server není dostupný. Zkontrolujte připojení a spuštění aplikace.' : error instanceof SyntaxError ? 'Server vrátil nečitelnou odpověď.' : error.message;
    $('error').hidden = false;
    $('status').textContent = loaded ? 'Zobrazená data pocházejí z posledního úspěšného načtení.' : 'Načtení se nezdařilo.';
  } finally {
    loading = false;
    $('list-view').setAttribute('aria-busy', 'false');
    renderRoute();
  }
}
window.addEventListener('hashchange', renderRoute);
loadRates();
