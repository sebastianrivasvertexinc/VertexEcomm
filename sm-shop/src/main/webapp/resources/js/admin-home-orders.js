(() => {
    'use strict';
    const panel = document.getElementById('home-orders');
    const form = panel.querySelector('form');
    const body = panel.querySelector('tbody');
    const summary = document.getElementById('home-order-summary');
    const details = document.getElementById('home-order-details').textContent;
    const statuses = new Map([...form.elements.status.options].map(option => [option.value, option.text]));
    const date = new Intl.DateTimeFormat(undefined, {dateStyle: 'medium', timeZone: 'UTC'});
    let pending;

    function amount(order) {
        if (order.total == null) return '—';
        const options = order.currency ? {style: 'currency', currency: order.currency, currencyDisplay: 'code'} : {};
        return new Intl.NumberFormat(undefined, options).format(order.total);
    }

    function render(order) {
        const row = body.insertRow();
        row.insertCell().textContent = '#' + order.id;
        row.insertCell().textContent = order.customer || '—';
        row.insertCell().textContent = order.date ? date.format(new Date(order.date)) : '—';
        row.insertCell().textContent = amount(order);
        const badge = document.createElement('span');
        badge.dataset.status = order.status || '';
        badge.textContent = statuses.get(order.status) || order.status || '—';
        row.insertCell().append(badge);
        row.insertCell().textContent = order.paymentModule || '—';
        const link = document.createElement('a');
        link.href = panel.dataset.details + '?id=' + encodeURIComponent(order.id);
        link.textContent = details;
        link.setAttribute('aria-label', details + ' #' + order.id);
        row.insertCell().append(link);
    }

    async function load() {
        pending?.abort();
        const request = pending = new AbortController();
        const filters = new URLSearchParams(new FormData(form));
        const headers = {'X-Requested-With': 'XMLHttpRequest', Accept: 'application/json'};
        if (panel.dataset.header) headers[panel.dataset.header] = panel.dataset.token;
        summary.classList.remove('ic-error');
        summary.textContent = summary.dataset.loading;
        body.replaceChildren();
        try {
            const response = await fetch(form.action, {method: 'POST', body: filters, headers, signal: request.signal});
            if (!response.ok) throw Error('Order search failed');
            const orders = await response.json();
            if (request.signal.aborted) return;
            orders.forEach(render);
            const filtered = [...filters.values()].some(value => value.trim());
            summary.textContent = orders.length ? summary.dataset.count + ' · ' + orders.length
                : filtered ? summary.dataset.none : summary.dataset.empty;
        } catch (error) {
            if (request.signal.aborted) return;
            body.replaceChildren();
            summary.classList.add('ic-error');
            summary.textContent = summary.dataset.error;
        }
    }

    form.addEventListener('submit', event => { event.preventDefault(); load(); });
    form.elements.status.addEventListener('change', load);
    form.addEventListener('reset', () => setTimeout(load, 0));
    load();
})();
