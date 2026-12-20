(() => {
  'use strict';
  const root = document.getElementById('invoice-codes');
  const el = name => document.getElementById('ic-' + name);
  const sku = el('sku'), filter = el('filter'), save = el('save');
  const changes = new Map(), approved = new Map();
  const key = (s, r) => r + ':' + s;
  const status = (text, error = false) => {
    el('status').textContent = text;
    el('status').classList.toggle('ic-error', error);
  };
  let data, busy = false;
  async function request(path, edits) {
    const headers = {'X-Requested-With': 'XMLHttpRequest', Accept: 'application/json'};
    if (root.dataset.header) headers[root.dataset.header] = root.dataset.token;
    const opts = {headers, cache: 'no-store'};
    if (edits) {
      opts.method = 'POST';
      headers['Content-Type'] = 'application/json';
      opts.body = JSON.stringify(edits);
    }
    const response = await fetch(root.dataset.url + path, opts);
    if (!(response.headers.get('Content-Type') || '').includes('json')) throw Error('Reload the page and check your admin session.');
    const result = await response.json();
    if (!response.ok) throw Error(result.message || 'Unable to process invoice codes.');
    return result;
  }
  function example(s, r) { return s === 'CB100' ? r.sample : null; }
  function valid(row) {
    const r = data.profiles.find(p => p.id === row.rule);
    return (!row.code && !row.unit) || (new RegExp('^(?:' + r.pattern + ')$').test(row.code)
      && ((!row.unit && r.id !== 'MX') || /^[A-Z0-9]{2,3}$/.test(row.unit)));
  }
  function stage(s, rule, code, unit) {
    const k = key(s, rule), old = approved.get(k);
    if (code === (old?.code || '') && unit === (old?.unit || '')) changes.delete(k);
    else changes.set(k, {sku: s, rule, code, unit, revision: old?.revision ?? null});
  }
  function summarize() {
    const rows = [...changes.values()], bad = rows.find(row => !valid(row));
    save.disabled = busy || !rows.length || !!bad;
    save.textContent = rows.length ? 'Approve and save (' + rows.length + ')' : 'Approve and save';
    if (bad) return status('Check the code or unit for ' + bad.sku + ' / ' + bad.rule + '.', true);
    const required = data.profiles.filter(p => p.required && !(sku.value === 'SHIPPING' && p.id === 'AE'));
    const count = required.filter(p => approved.has(key(sku.value, p.id))).length;
    const missing = required.filter(p => !approved.has(key(sku.value, p.id)) && !example(sku.value, p)).length;
    status(count + ' approved · ' + missing + ' missing shared codes · ' + rows.length + ' edits across all products');
  }
  function render() {
    const s = sku.value;
    el('lines').replaceChildren();
    el('examples').disabled = s !== 'CB100';
    el('suggest').disabled = s === 'SHIPPING';
    for (const r of data.profiles) {
      if (s === 'SHIPPING' && r.id === 'AE') continue;
      const k = key(s, r.id), saved = approved.get(k), sample = example(s, r);
      if (filter.value === 'missing' && (!r.required || sample || saved) && !changes.has(k)) continue;
      if (filter.value && filter.value !== 'missing' && !r.id.startsWith(filter.value)) continue;
      const tr = el('lines').insertRow();
      for (const text of [r.country, r.scope, r.scheme + (r.required ? '' : ' (optional)')]) tr.insertCell().textContent = text;
      const row = changes.get(k) || saved;
      const input = (name, pattern, max) => {
        const field = document.createElement('input');
        field.setAttribute('aria-label', r.country + ' ' + r.scheme + ' ' + name);
        field.value = row?.[name] || '';
        field.placeholder = sample?.[name] || '';
        field.pattern = pattern;
        field.maxLength = max;
        tr.insertCell().append(field);
        return field;
      };
      const code = input('code', r.pattern, 40), unit = input('unit', '[A-Z0-9]{2,3}', 3);
      const cell = tr.insertCell();
      const badge = () => {
        const state = changes.has(k) ? 'review' : saved ? 'approved' : sample ? 'example' : r.required ? 'missing' : 'optional';
        cell.dataset.state = state;
        cell.textContent = {review: code.value ? 'Review edit' : 'Remove override', approved:'Approved',
          example:'Sandbox example', missing:'Missing', optional:'Optional'}[state];
      };
      const edit = () => {
        stage(s, r.id, code.value.trim(), unit.value.trim().toUpperCase());
        badge();
        summarize();
      };
      code.oninput = unit.oninput = edit;
      badge();
    }
    if (!el('lines').children.length) el('lines').insertRow().insertCell().textContent = 'No matching rows.';
    summarize();
  }
  function propose(s, codes) {
    for (const [id, value] of Object.entries(codes)) {
      if (!value || changes.has(key(s, id)) || approved.has(key(s, id))) continue;
      stage(s, id, value.code, value.unit);
    }
    filter.value = '';
    render();
  }
  async function load() {
    data = await request('data.html');
    approved.clear();
    for (const row of data.saved) approved.set(key(row.sku, row.rule), row);
    const selected = sku.value || 'CB100';
    sku.replaceChildren(...data.skus.map(s => new Option(s, s)));
    if (data.skus.includes(selected)) sku.value = selected;
    if (filter.options.length === 2) {
      for (const r of data.profiles) {
        if (r.id.length === 2) filter.add(new Option(r.country, r.id));
      }
      const country = new URLSearchParams(location.search).get('country');
      if (data.profiles.some(r => r.id === country)) filter.value = country;
    }
    render();
  }
  sku.onchange = () => { el('hint').textContent = 'Review each suggested code before saving.'; render(); };
  filter.onchange = render;
  el('reset').onclick = () => { changes.clear(); render(); };
  el('examples').onclick = () => propose(sku.value, Object.fromEntries(data.profiles.map(r => [r.id, r.sample])));
  el('suggest').onclick = async () => {
    const s = sku.value;
    try {
      const result = await request('suggest.html?sku=' + encodeURIComponent(s));
      if (sku.value !== s || busy) return;
      el('hint').textContent = result.name + ' — ' + result.reason;
      propose(s, result.codes);
    } catch (e) { status(e.message, true); }
  };
  const header = 'sku,profile,code,unit';
  const plain = s => !/[,"\r\n]/.test(s) && !/^\s*[=+\-@]/.test(s);
  el('export').onclick = () => {
    const lines = [header];
    for (const row of approved.values()) {
      if (!plain(row.sku)) return status('CSV export requires plain SKUs.', true);
      lines.push([row.sku, row.rule, row.code, row.unit].join(','));
    }
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([lines.join('\r\n')], {type: 'text/csv'}));
    a.download = 'invoice-classifications.csv';
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  };
  el('import').onchange = async e => {
    const file = e.target.files[0];
    e.target.value = '';
    if (!file) return;
    try {
      if (file.size > 1000000) throw Error('Use a CSV under 1 MB.');
      const lines = (await file.text()).trimEnd().split(/\r?\n/);
      if (lines.shift() !== header || !lines.length || lines.length > 5000) throw Error('Check the CSV header and row count.');
      const seen = new Set();
      const rows = lines.map((line, i) => {
        const [s, r, code, unit, extra] = line.split(',').map(v => v.trim());
        const k = key(s, r);
        if (!plain(s) || !data.skus.includes(s) || !data.profiles.some(p => p.id === r) || !code ||
            unit === undefined || extra !== undefined || seen.has(k) || changes.has(k) ||
            (s === 'SHIPPING' && r === 'AE') || !valid({rule:r, code, unit})) throw Error('Check CSV row ' + (i + 2) + ' for invalid or duplicate values.');
        seen.add(k);
        return [s, r, code, unit];
      });
      rows.forEach(row => stage(...row));
      sku.value = rows[0][0]; filter.value = ''; render();
      el('hint').textContent = 'Imported for review. Select each SKU to check the staged changes.';
    } catch (err) { status(err.message, true); }
  };
  save.onclick = async () => {
    if (busy || !changes.size) return;
    const rows = [...changes.values()];
    if (!confirm('Approve ' + rows.length + ' changes across ' + new Set(rows.map(r => r.sku)).size + ' SKUs for DEFAULT checkout?')) return;
    busy = true;
    root.inert = true;
    try {
      await request('save.html', rows);
      changes.clear();
      await load();
      el('hint').textContent = 'Saved. New orders will use the updated codes.';
    } catch (e) { status(e.message, true); }
    finally { busy = false; root.inert = false; }
  };
  root.inert = true;
  load().then(() => { root.inert = false; }).catch(e => { root.inert = false; status(e.message, true); });
})();
