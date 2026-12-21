(() => {
  'use strict';
  const root = document.getElementById('invoice-codes');
  const el = name => document.getElementById('ic-' + name);
  const sku = el('sku'), filter = el('filter'), save = el('save');
  const dialog = el('approval'), cancel = el('cancel'), confirmSave = el('confirm');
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
  function example(s, r) { return data.examples[s]?.codes?.[r.id]; }
  let selection = 0;
  const validate = el('validate'), test = el('test'), quote = el('quote');
  const money = new Intl.NumberFormat('en-US', {style: 'currency', currency: 'USD'});
  function driverStatus(state, message) {
    el('check').dataset.state = state;
    el('check').textContent = state;
    el('detail').textContent = message;
  }
  async function checkDrivers() {
    const id = selection;
    validate.disabled = true;
    driverStatus('Checking…', 'Looking up ' + sku.value + ' in O Series.');
    try {
      const result = await request('drivers.html?sku=' + encodeURIComponent(sku.value));
      if (selection === id) driverStatus(result.status, result.message);
    } catch (error) {
      if (selection === id) driverStatus('Unavailable', error.message);
    } finally {
      if (selection === id) validate.disabled = false;
    }
  }
  function selectItem() {
    selection++;
    filter.disabled = !sku.value;
    validate.disabled = !sku.value;
    el('reset').disabled = !sku.value;
    el('mode').value = 'both';
    el('mode').disabled = !sku.value;
    quote.textContent = '';
    test.disabled = !sku.value;
    if (!sku.value) {
      driverStatus('Select a product', '');
      el('basis').textContent = '';
      return;
    }
    el('basis').textContent = 'Philadelphia, PA 19107 · ' +
      (sku.value === 'SHIPPING' ? '$12 shipping sample' : 'One item at the DEFAULT price') +
      ' · Anonymous quote only. No order or invoice is created.';
    checkDrivers();
  }
  validate.onclick = checkDrivers;
  el('mode').onchange = () => { quote.textContent = ''; };
  test.onclick = async () => {
    const id = selection;
    el('mode').disabled = test.disabled = true;
    quote.classList.remove('ic-error');
    quote.textContent = 'Requesting quotation…';
    try {
      const q = await request('test-calculation.html', {sku: sku.value, skuOnly: el('mode').value === 'sku'});
      if (selection !== id) return;
      quote.textContent = [q.sku + (q.productClass ? ' · ' + q.productClass : '') + ' · ' +
          money.format(q.price) + ' + ' + money.format(q.tax) + ' tax = ' + money.format(q.total),
        ...q.rules.map(r => [r.jurisdiction, r.result, money.format(r.tax), r.rule].filter(Boolean).join(' · ')),
        'The tax amount alone cannot confirm which mapping Vertex used.'].join('\n');
    } catch (error) {
      if (selection !== id) return;
      quote.textContent = error.message;
      quote.classList.add('ic-error');
    } finally {
      if (selection === id) el('mode').disabled = test.disabled = false;
    }
  };
  function review() {
    const item = data.examples[sku.value];
    el('hint').textContent = item?.codes
      ? [item.product, item.gtin && 'GTIN ' + item.gtin, item.review].filter(Boolean).join(' · ')
      : 'Review each suggested code before saving.';
  }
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
    el('examples').disabled = !data.examples[s]?.codes;
    el('suggest').disabled = !s || s === 'SHIPPING';
    if (!s) {
      save.disabled = true;
      return status('This SKU is no longer in the DEFAULT catalog. Select another product.', true);
    }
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
    const params = new URLSearchParams(location.search);
    const selected = sku.value || params.get('sku');
    sku.replaceChildren(...data.skus.map(s => new Option(s, s)));
    // An unknown SKU leaves the picker empty so another product cannot be edited by accident.
    if (selected) sku.value = selected;
    if (filter.options.length === 2) {
      for (const r of data.profiles) {
        if (r.id.length === 2) filter.add(new Option(r.country, r.id));
      }
      const country = params.get('country');
      if (data.profiles.some(r => r.id === country)) filter.value = country;
    }
    selectItem();
    review();
    render();
  }
  sku.onchange = () => { selectItem(); review(); render(); };
  filter.onchange = render;
  el('reset').onclick = () => { changes.clear(); review(); render(); };
  el('examples').onclick = () => { review(); propose(sku.value, data.examples[sku.value].codes); };
  el('suggest').onclick = async () => {
    const s = sku.value;
    try {
      const result = await request('suggest.html?sku=' + encodeURIComponent(s));
      if (sku.value !== s || dialog.open) return;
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
      if (dialog.open) return status('Import paused. Select the CSV again after review.', true);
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
      sku.value = rows[0][0]; filter.value = ''; selectItem(); render();
      el('hint').textContent = 'Imported for review. Select each SKU to check the staged changes.';
    } catch (err) { status(err.message, true); }
  };
  function showReview(title, message, error = false) {
    el('title').textContent = title;
    el('message').textContent = message;
    el('message').classList.toggle('ic-error', error);
  }
  save.onclick = () => {
    if (save.disabled || dialog.open) return;
    const rows = [...changes.values()];
    const skus = [...new Set(rows.map(row => row.sku))];
    const count = rows.length === 1 ? '1 change' : rows.length + ' changes';
    el('summary').textContent = count + (skus.length === 1 ? ' for ' + skus[0] : ' across ' + skus.length + ' SKUs');
    const removals = rows.filter(row => !row.code).length;
    const note = removals === 1 ? ' One override will be removed.'
      : removals ? ' ' + removals + ' overrides will be removed.' : '';
    showReview('Approve invoice codes?', 'New orders from DEFAULT will use these changes.' + note);
    cancel.textContent = 'Cancel';
    confirmSave.hidden = false;
    dialog.showModal();
  };
  cancel.onclick = () => dialog.close();
  dialog.oncancel = event => { if (busy) event.preventDefault(); };
  confirmSave.onclick = async () => {
    if (!dialog.open || busy || confirmSave.hidden) return;
    busy = true;
    cancel.disabled = confirmSave.disabled = true;
    showReview('Saving invoice codes', 'Saving changes for DEFAULT checkout…');
    let saved = false;
    try {
      await request('save.html', [...changes.values()]);
      saved = true;
      changes.clear();
      save.disabled = true;
      await load();
      showReview('Invoice codes saved', 'New orders from DEFAULT will use the updated codes.');
      cancel.textContent = 'Done';
    } catch (e) {
      const message = saved ? 'Changes were saved. Reload this page before editing again.' : e.message;
      showReview(saved ? 'Unable to refresh codes' : 'Unable to save codes', message, true);
      status(message, true);
      cancel.textContent = saved ? 'Reload page' : 'Back to edits';
      if (saved) dialog.addEventListener('close', () => location.reload(), {once: true});
    } finally {
      busy = false;
      confirmSave.hidden = true;
      cancel.disabled = confirmSave.disabled = false;
      cancel.focus();
    }
  };
  root.inert = true;
  load().then(() => { root.inert = false; }).catch(e => { root.inert = false; status(e.message, true); });
})();
