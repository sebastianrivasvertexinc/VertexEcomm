(() => {
    const panel = document.querySelector('[data-croatia-payment]');
    if (!panel) return;
    const country = panel.closest('.einvoicing-country');
    const invoice = country.querySelector('[data-payment-invoice]');
    const report = country.querySelector('[data-payment-report]');
    const invoiceReadOnly = invoice.readOnly;
    const reportReadOnly = report.readOnly;
    const submit = panel.querySelector('[data-payment-submit]');
    const check = panel.querySelector('[data-payment-check]');
    const notice = panel.querySelector('[data-payment-notice]');
    const result = panel.querySelector('[data-payment-result]');
    const card = panel.querySelector('[data-invoice-transmission]');
    const transportStates = new Map([
        ['Submitted', 'queued'],
        ['Processing', 'processing'],
        ['Transmitted', 'awaiting-recipient'],
        ['Processing failed', 'error'],
        ['Temporary processing error', 'transient-error'],
        ['Handled', 'handled'],
        ['Retained', 'retained']
    ]);
    const uuid = /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i;
    let currentInvoice = panel.dataset.currentInvoice;
    let busy = false;
    let deadline = 0;
    let timer;

    function update() {
        if (submit) submit.disabled = busy || !currentInvoice || invoice.value.trim() !== currentInvoice || Boolean(report.value.trim());
        check.disabled = busy || !uuid.test(invoice.value.trim()) || !uuid.test(report.value.trim());
    }

    function display(invoiceId, data) {
        let state = transportStates.get(data.transportStatus) || 'pending';
        if (data.acknowledgement.startsWith('Payment e-report accepted')) state = 'completed';
        else if (data.acknowledgement.startsWith('Payment e-report rejected')) state = 'recipient-rejected';
        window.einvoiceTransmission.setState(card, state);
        for (const [selector, label, value] of [
            ['[data-payment-transport]', null, data.transportStatus],
            ['[data-payment-ack]', null, data.acknowledgement],
            ['[data-payment-reporting-id]', '[data-payment-reporting-label]', data.reportingId],
            ['[data-payment-request-id]', '[data-payment-request-label]', data.requestId],
            ['[data-payment-diagnostic]', '[data-payment-diagnostic-label]', data.diagnostic]
        ]) {
            const field = panel.querySelector(selector);
            field.textContent = value || '';
            if (label) {
                field.hidden = !value;
                panel.querySelector(label).hidden = !value;
            }
        }
        result.hidden = false;
        document.dispatchEvent(new CustomEvent('croatia-sandbox-payment-status', {detail: {
            invoiceId, acknowledgement: data.acknowledgement
        }}));
    }

    function reset() {
        clearTimeout(timer);
        deadline = 0;
        result.hidden = notice.hidden = true;
        window.einvoiceTransmission.setState(card, 'ready');
        update();
    }

    async function request(send) {
        clearTimeout(timer);
        const url = new URL(panel.dataset.endpoint, location.href);
        const invoiceId = invoice.value.trim();
        const params = new URLSearchParams({invoiceMessageId: invoiceId});
        const options = {method: send ? 'POST' : 'GET', cache: 'no-store', headers: {
            Accept: 'application/json', 'X-Vertex-Sandbox-Token': panel.dataset.token
        }};
        if (send) options.body = params;
        else {
            url.searchParams.set('invoiceMessageId', params.get('invoiceMessageId'));
            url.searchParams.set('paymentMessageId', report.value.trim());
        }
        busy = true;
        invoice.readOnly = report.readOnly = true;
        update();
        notice.hidden = false;
        notice.textContent = send ? 'Submitting payment report…' : 'Checking payment acknowledgement…';
        if (send) window.einvoiceTransmission.setState(card, 'sending');
        try {
            const response = await fetch(url, options);
            const data = await response.json();
            if (invoiceId !== invoice.value.trim()) return;
            if (!response.ok) throw new Error(data.message);
            if (send) {
                report.value = data.paymentMessageId;
                deadline = Date.now() + 300000;
                display(invoiceId, {transportStatus: 'Submitted', acknowledgement: 'Awaiting payment e-report acknowledgement'});
            } else {
                display(invoiceId, data);
                if (data.terminal === 'true') deadline = 0;
            }
            notice.hidden = true;
        } catch (error) {
            deadline = 0;
            if (invoiceId === invoice.value.trim()) {
                if (send) window.einvoiceTransmission.setState(card, 'submission-error');
                notice.textContent = error.message || 'The payment e-report result is unavailable.';
            }
        } finally {
            busy = false;
            invoice.readOnly = invoiceReadOnly;
            report.readOnly = reportReadOnly;
            update();
            if (!document.hidden && Date.now() < deadline && !check.disabled) timer = setTimeout(() => request(false), 12000);
        }
    }

    for (const input of [invoice, report]) {
        input.addEventListener('input', reset);
        input.addEventListener('keydown', event => { if (event.key === 'Enter') event.preventDefault(); });
    }
    document.addEventListener('croatia-sandbox-invoice', event => {
        currentInvoice = event.detail;
        invoice.value = currentInvoice;
        report.value = '';
        reset();
    });
    submit?.addEventListener('click', () => request(true));
    check.addEventListener('click', () => request(false));
    update();
    if (!check.disabled && currentInvoice === invoice.value.trim()) request(false);
})();
