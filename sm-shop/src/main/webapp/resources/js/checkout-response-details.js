(() => {
    const taxSource = document.getElementById('checkoutTaxNotes');
    const taxBreakdown = document.getElementById('checkoutTaxBreakdown');
    const taxStatus = document.getElementById('checkoutTaxUpdate');
    const restCalls = document.getElementById('restCalls');
    const restStatus = document.getElementById('checkoutRestUpdate');
    if (!taxSource && !restCalls) return;

    let previousTaxes;
    let displayedTaxes;
    let previousCalls;
    let displayedCalls;
    const openTaxGroups = new Set();

    function element(tag, text, className) {
        const node = document.createElement(tag);
        if (text != null) node.textContent = text;
        if (className) node.className = className;
        return node;
    }

    function changeBadge(text) {
        return element('span', text, 'checkout-response-change');
    }

    function keyed(rows, identity) {
        const counts = new Map();
        for (const row of rows) {
            const base = identity(row);
            const occurrence = (counts.get(base) || 0) + 1;
            counts.set(base, occurrence);
            row.key = JSON.stringify([base, occurrence]);
        }
        return new Map(rows.map(row => [row.key, row]));
    }

    function parseTaxes(notes) {
        const rows = [];
        let group = '';
        for (const rawLine of notes.split(/\r\n|\n|\r/)) {
            const line = rawLine.trim();
            if (!line) continue;
            const money = /^(.*?)\s+-\s+([−+-]?[\d.,]+)$/.exec(line);
            let label = money?.[1] || line;
            const amount = money?.[2] || '';
            let type = 'tax';
            let rate = '';
            let jurisdiction = '';
            if (amount && /\s+-\s+TOTAL ITEM TAX$/i.test(label)) {
                type = 'product';
                label = label.replace(/\s+-\s+TOTAL ITEM TAX$/i, '');
            } else if (amount && /^(TAX|GST\/HST|VAT TOTAL)$/i.test(label)) {
                type = 'total';
            } else if (amount) {
                const percentage = /\s*\(([−+-]?[\d.,]+\s*%)\)$/.exec(label);
                if (percentage) {
                    rate = percentage[1];
                    label = label.slice(0, percentage.index);
                }
                const location = /^(.*?) in the (.+)$/i.exec(label);
                if (location) {
                    label = location[1];
                    jurisdiction = location[2];
                }
                if (/\bfees?\b/i.test(label)) rate = '';
            }
            rows.push({type, label, amount, rate, jurisdiction, group});
            if (type === 'product') group = label;
        }
        const map = keyed(rows, row => JSON.stringify([
            row.type, row.type === 'tax' ? row.group : '', row.label, row.jurisdiction
        ]));
        return {rows, map};
    }

    function renderTaxRow(row, previous, change, disclosure = false) {
        const item = element(disclosure ? 'summary' : 'div', null, 'checkout-response-row checkout-tax-' + row.type);
        if (change) item.dataset.change = change;
        const label = element('span', null, 'checkout-response-label');
        const product = row.type === 'product' ? /^(.*?)\s*\(([^()]*)\)$/.exec(row.label) : null;
        const name = row.type === 'total' && row.label === 'TAX' ? 'Total tax' : product?.[1] || row.label;
        label.append(element(row.type === 'tax' ? 'span' : 'strong', name));
        if (product?.[2]) label.append(element('small', 'SKU ' + product[2]));
        if (row.jurisdiction) label.append(element('small', row.jurisdiction));
        if (change) label.append(changeBadge(change));
        item.append(label);
        if (row.amount) {
            const value = element('span', null, 'checkout-response-value');
            if (row.type === 'product') value.append(element('small', 'Item tax'));
            if (row.rate) value.append(element('small', row.rate));
            value.append(element(row.type === 'tax' ? 'span' : 'strong', row.amount));
            if (previous && (previous.rate !== row.rate || previous.amount !== row.amount)) {
                const was = [previous.rate, previous.amount].filter(Boolean).join(' · ');
                if (was) value.append(element('small', 'Was ' + was));
            }
            item.append(value);
        }
        return item;
    }

    function updateTaxes(notes, complete = true) {
        if (!taxSource || !taxBreakdown) return;
        const value = typeof notes === 'string' ? notes : '';
        taxSource.value = value;
        taxSource.hidden = true;
        taxBreakdown.hidden = false;
        if (complete && displayedTaxes === value) return;
        displayedTaxes = complete ? value : undefined;
        const {rows, map} = parseTaxes(value);
        const content = document.createDocumentFragment();
        const focusedGroup = document.activeElement.closest('details[data-tax-group]')?.dataset.taxGroup;
        for (const details of taxBreakdown.querySelectorAll('details[data-tax-group]')) {
            if (details.open) openTaxGroups.add(details.dataset.taxGroup);
            else openTaxGroups.delete(details.dataset.taxGroup);
        }
        const changedDetails = new Map();
        let group;
        let changes = 0;
        for (const [index, row] of rows.entries()) {
            const earlier = complete ? previousTaxes?.get(row.key) : undefined;
            const change = !complete || !previousTaxes ? ''
                : !earlier ? 'New' : earlier.amount !== row.amount || earlier.rate !== row.rate ? 'Updated' : '';
            if (change) changes++;
            const disclosure = row.type === 'product' && rows[index + 1]?.type === 'tax';
            if (row.type === 'product' || row.type === 'total' || !group) {
                group = element(disclosure ? 'details' : 'div', null, 'checkout-response-card');
                if (disclosure) {
                    group.dataset.taxGroup = row.key;
                    group.open = openTaxGroups.has(row.key);
                }
                content.append(group);
            }
            group.append(renderTaxRow(row, earlier, change, disclosure));
            if (change && row.type === 'tax' && group.dataset.taxGroup) {
                changedDetails.set(group, (changedDetails.get(group) || 0) + 1);
            }
            if (row.type === 'total') group = undefined;
        }
        for (const [details, count] of changedDetails) {
            const label = details.firstElementChild.querySelector('.checkout-response-label');
            label.append(changeBadge(count === 1 ? '1 tax line changed' : count + ' tax lines changed'));
        }
        const removed = complete && previousTaxes
            ? [...previousTaxes.keys()].filter(key => !map.has(key)).length : 0;
        taxBreakdown.replaceChildren(rows.length ? content : element('p', taxSource.placeholder, 'checkout-response-empty'));
        if (focusedGroup) {
            const details = [...taxBreakdown.querySelectorAll('details[data-tax-group]')]
                .find(item => item.dataset.taxGroup === focusedGroup);
            details?.firstElementChild.focus({preventScroll: true});
        }
        taxStatus.hidden = !changes && !removed;
        taxStatus.textContent = [changes && changes + ' updated or new', removed && removed + ' removed']
            .filter(Boolean).join(' · ');
        if (complete && (previousTaxes || rows.length)) previousTaxes = map;
    }

    function parseCall(raw) {
        const text = String(raw).trim();
        const parts = /^(.+?) - ([A-Z]+) ([^\r\n]*?) - (HTTP \d+|NO RESPONSE|SDK RESPONSE|SDK ERROR)\r?\nRequest:\r?\n([\s\S]*?)\r?\nResponse:(?:\r?\n([\s\S]*))?$/.exec(text);
        if (!parts) return {service: 'Tax service message', method: '', endpoint: '', outcome: '', request: '', response: text};
        const [, service, method, endpoint, outcome, request, response] = parts;
        return {service, method, endpoint, outcome, request, response: response || ''};
    }

    function payloadChanges(before, after) {
        if (before === after) return [];
        try {
            const changes = [];
            function compare(oldValue, newValue, path) {
                if (changes.length >= 13 || Object.is(oldValue, newValue)) return;
                const bothObjects = oldValue != null && newValue != null
                    && typeof oldValue === 'object' && typeof newValue === 'object'
                    && Array.isArray(oldValue) === Array.isArray(newValue);
                if (!bothObjects) {
                    changes.push([path || 'Message', oldValue === undefined ? 'New' : newValue === undefined ? 'Removed' : 'Updated']);
                    return;
                }
                for (const key of new Set([...Object.keys(oldValue), ...Object.keys(newValue)])) {
                    const childPath = Array.isArray(newValue) ? path + '[' + key + ']' : path ? path + '.' + key : key;
                    compare(Object.hasOwn(oldValue, key) ? oldValue[key] : undefined,
                        Object.hasOwn(newValue, key) ? newValue[key] : undefined, childPath);
                    if (changes.length >= 13) break;
                }
            }
            compare(JSON.parse(before), JSON.parse(after), '');
            return changes;
        } catch {
            // Plain-text messages still show the updated badge and full message.
            return [];
        }
    }

    function formatPayload(text) {
        const value = text.trim();
        try {
            JSON.parse(value);
        } catch {
            return value;
        }
        // Keep numeric tokens exactly as sent, including decimal precision.
        const tokens = value.match(/"(?:\\.|[^"\\])*"|[{}\[\],:]|[^\s{}\[\],:"]+/g) || [];
        let depth = 0;
        let output = '';
        const line = () => '\n' + '  '.repeat(depth);
        for (let index = 0; index < tokens.length; index++) {
            const token = tokens[index];
            if (token === '{' || token === '[') {
                output += token;
                depth++;
                if (tokens[index + 1] !== '}' && tokens[index + 1] !== ']') output += line();
            } else if (token === '}' || token === ']') {
                depth--;
                if (tokens[index - 1] !== '{' && tokens[index - 1] !== '[') output += line();
                output += token;
            } else if (token === ',') output += ',' + line();
            else if (token === ':') output += ': ';
            else output += token;
        }
        return output;
    }

    function renderPayload(record, property, previous, openKeys) {
        const value = record[property];
        const changed = previous && previous[property] !== value;
        const details = element('details', null, 'checkout-response-payload');
        details.dataset.payload = JSON.stringify([record.key, property]);
        details.open = openKeys.has(details.dataset.payload) || Boolean(changed);
        const summary = element('summary', property === 'request' ? 'Request' : 'Response');
        if (changed) summary.append(changeBadge('Updated'));
        details.append(summary);
        if (changed) {
            const changes = payloadChanges(previous[property], value);
            if (changes.length) {
                const list = element('ul', null, 'checkout-response-changed-fields');
                for (const [field, change] of changes.slice(0, 12)) {
                    const item = element('li');
                    item.append(element('code', field), changeBadge(change));
                    list.append(item);
                }
                if (changes.length > 12) list.append(element('li', 'More fields changed. See the full message below.'));
                details.append(list);
            }
        }
        details.append(element('pre', formatPayload(value) || 'No message body.'));
        return details;
    }

    function updateCalls(calls) {
        if (!restCalls) return;
        const source = Array.isArray(calls) ? calls.filter(call => typeof call === 'string' && call.trim()) : [];
        const signature = JSON.stringify(source);
        if (displayedCalls === signature) return;
        displayedCalls = signature;
        const records = source.map(parseCall);
        const current = keyed(records, record => JSON.stringify([record.service, record.method, record.endpoint]));
        const openKeys = new Set([...restCalls.querySelectorAll('details[open]')].map(details => details.dataset.payload));
        let changedCalls = 0;
        const content = records.map(record => {
            const previous = previousCalls?.get(record.key);
            const change = !previousCalls ? '' : !previous ? 'New'
                : ['outcome', 'request', 'response'].some(key => record[key] !== previous[key]) ? 'Updated' : '';
            if (change) changedCalls++;
            const card = element('article', null, 'checkout-response-card checkout-call');
            if (change) card.dataset.change = change;
            const heading = element('div', null, 'checkout-response-row');
            heading.append(element('strong', record.service), element('span', record.outcome, 'checkout-response-value'));
            if (change) heading.firstChild.append(changeBadge(change));
            card.append(heading);
            if (record.method) card.append(element('p', record.method + ' ' + record.endpoint, 'checkout-call-endpoint'));
            for (const property of ['request', 'response']) {
                if (record[property] || previous?.[property]) card.append(renderPayload(record, property, previous, openKeys));
            }
            return card;
        });
        const removed = previousCalls ? [...previousCalls.keys()].filter(key => !current.has(key)).length : 0;
        restCalls.replaceChildren(...(content.length ? content
            : [element('p', restCalls.dataset.emptyMessage, 'checkout-response-empty')]));
        if (restStatus) {
            restStatus.hidden = !changedCalls && !removed;
            restStatus.textContent = [changedCalls && changedCalls + ' updated or new', removed && removed + ' no longer present']
                .filter(Boolean).join(' · ');
        }
        if (previousCalls || records.length) previousCalls = current;
    }

    window.checkoutResponseDetails = {updateTaxes, updateCalls};
    if (taxSource) updateTaxes(taxSource.value);
    if (!restCalls) return;
    const savedCalls = [...restCalls.querySelectorAll('[data-rest-source]')].map(node => node.textContent);
    updateCalls(savedCalls);

    const restPanel = restCalls.closest('.rest-calls-panel');
    const documentsUrl = restPanel.dataset.invoiceDocumentsUrl;
    const invoiceRequests = new Map();
    function showInvoiceRequests(calls) {
        for (const raw of calls) {
            const {service, method, endpoint} = parseCall(raw);
            invoiceRequests.set(JSON.stringify([service, method, endpoint]), raw);
        }
        updateCalls([...savedCalls, ...invoiceRequests.values()]);
    }
    document.addEventListener('einvoice-rest-calls', event => showInvoiceRequests(event.detail));
    if (!documentsUrl) return;
    const documentsStatus = document.getElementById('invoiceDocumentsStatus');
    let loading = false;
    let refreshPending = false;
    async function loadDocuments() {
        if (!restPanel.open) return;
        if (loading) {
            refreshPending = true;
            return;
        }
        loading = true;
        documentsStatus.textContent = 'Checking Vertex invoice documents…';
        documentsStatus.hidden = false;
        try {
            const response = await fetch(documentsUrl, {
                headers: {Accept: 'application/json'},
                cache: 'no-store',
                signal: window.AbortSignal?.timeout?.(30000)
            });
            const calls = await response.json();
            if (Array.isArray(calls)) showInvoiceRequests(calls);
            if (!response.ok) throw new Error('Invoice document lookup failed');
            documentsStatus.hidden = true;
        } catch {
            documentsStatus.textContent = 'Vertex invoice documents are unavailable. Reopen REST calls to try again.';
        } finally {
            loading = false;
            if (refreshPending) {
                refreshPending = false;
                loadDocuments();
            }
        }
    }
    restPanel.addEventListener('toggle', loadDocuments);
    document.addEventListener('einvoice-processing-complete', loadDocuments);
})();
