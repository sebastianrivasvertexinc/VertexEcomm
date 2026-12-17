(() => {
    const panel = document.getElementById('einvoicing-sandbox');
    if (!panel) return;
    const route = panel.querySelector('[data-sandbox-route]');
    const sender = panel.querySelector('[data-sandbox-sender]');
    const sellerVat = panel.querySelector('[data-sandbox-seller-vat]');
    const buyerNip = panel.querySelector('[data-sandbox-buyer-nip]');
    const buyerOib = panel.querySelector('[data-sandbox-buyer-oib]');
    const sellerEndpoint = panel.querySelector('[data-sandbox-seller-endpoint]');
    const buyerEndpoint = panel.querySelector('[data-sandbox-buyer-endpoint]');
    const submittedSeller = panel.querySelector('[data-sandbox-submitted-seller]');
    const submittedBuyer = panel.querySelector('[data-sandbox-submitted-buyer]');
    const message = panel.querySelector('[data-sandbox-message]');
    const order = panel.querySelector('[data-sandbox-order]');
    const send = panel.querySelector('[data-sandbox-send]');
    const check = panel.querySelector('[data-sandbox-status]');
    const link = panel.querySelector('[data-sandbox-link]');
    const card = panel.querySelector('[data-invoice-transmission]');
    const badge = panel.querySelector('[data-sandbox-badge]');
    const routeLabel = panel.querySelector('[data-sandbox-route-label]');
    const recipient = panel.querySelector('[data-transmission-recipient]');
    const result = panel.querySelector('[data-sandbox-result]');
    const reference = panel.querySelector('[data-sandbox-reference]');
    const metadata = panel.querySelector('[data-sandbox-message-meta]');
    const croatia = panel.querySelector('[data-croatia-status]');
    let latestId = panel.dataset.messageId;
    let latestRoute = panel.dataset.lastRoute;
    let buyerReference = panel.dataset.buyerReference;
    let submittedSellerEndpoint = panel.dataset.submittedSeller;
    let submittedBuyerEndpoint = panel.dataset.submittedBuyer;
    let latestState = 'queued';
    let latestLabel = 'Submitted';
    let deadline = latestId ? Date.now() + 300000 : 0;
    let timer;
    let busy = false;

    function update() {
        const matches = latestId && latestRoute === route.value && (!message || latestId === message.value.trim());
        send.disabled = busy || Boolean(buyerNip && !buyerNip.value.trim()) || Boolean(buyerOib && !buyerOib.value.trim());
        if (sellerVat) sellerVat.disabled = busy;
        check.disabled = busy || !matches;
        if (sender) sender.disabled = busy;
        if (buyerNip) buyerNip.disabled = busy;
        if (buyerOib) buyerOib.disabled = busy;
        if (link) link.disabled = busy || !/^[1-9]\d{0,18}$/.test(order.value.trim())
            || !/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(message.value.trim())
            || (route.value === 'FRANCE_PEPPOL' && !matches);
        metadata.hidden = !matches || card.dataset.transmissionState === 'sending';
        metadata.querySelector('[data-transmission-message]').textContent = latestId || '';
        reference.hidden = !buyerReference;
        reference.querySelector('code').textContent = buyerReference || '';
        if (submittedSeller && submittedBuyer) {
            submittedSeller.hidden = !submittedSellerEndpoint;
            submittedBuyer.hidden = !submittedBuyerEndpoint;
            submittedSeller.querySelector('code').textContent = submittedSellerEndpoint || '';
            submittedBuyer.querySelector('code').textContent = submittedBuyerEndpoint || '';
        }
    }

    function showCroatiaStatus(data, fallback) {
        if (!croatia) return;
        for (const [selector, status] of [
            ['[data-buyer-delivery]', data.buyerDelivery],
            ['[data-fiscalisation]', data.fiscalisation],
            ['[data-e-reporting]', data.eReporting]
        ]) {
            const field = croatia.querySelector(selector);
            const label = status || fallback;
            if (field.textContent !== label) field.textContent = label;
        }
    }

    function validDic(value) {
        return /^[1-7]\d{9}$/.test(value) && Number(value) % 11 === 0;
    }

    function previewSellerEndpoint() {
        if (!sellerEndpoint) return;
        const normalized = sellerVat.value.replace(/\s/g, '').toUpperCase();
        const dic = normalized ? normalized.replace(/^SK/, '') : sellerEndpoint.dataset.savedSellerDic.replace(/\s/g, '');
        sellerEndpoint.textContent = validDic(dic)
            ? `Seller Peppol endpoint 0245:${dic} (${normalized ? 'VAT override' : 'saved seller DIČ'})`
            : normalized ? 'Enter a VAT ID with a valid Slovak DIČ.' : 'Save a seller DIČ or enter a VAT override.';
    }

    function show(state, label, notice = '') {
        window.einvoiceTransmission.setState(card, state);
        if (badge.textContent !== label) badge.textContent = label;
        result.hidden = !notice;
        result.textContent = notice;
    }

    function scheduleStatus() {
        clearTimeout(timer);
        if (!document.hidden && Date.now() < deadline && latestId && latestRoute === route.value) {
            timer = setTimeout(() => {
                if (!check.disabled) request('status');
            }, 8000);
        }
    }

    function selectRoute() {
        panel.querySelectorAll('[data-sandbox-config-route]').forEach(fieldset => {
            fieldset.hidden = fieldset.dataset.sandboxConfigRoute !== route.value;
        });
        const matches = latestId && latestRoute === route.value;
        routeLabel.textContent = route.selectedOptions[0].textContent.trim();
        if (recipient) {
            recipient.textContent = route.value === 'POLAND_B2B' ? 'KSeF sandbox'
                : route.value.endsWith('_B2G') ? 'Synthetic public authority' : 'Synthetic business buyer';
        }
        if (message) message.value = matches ? latestId : '';
        show(matches ? latestState : 'ready', matches ? latestLabel : 'Ready to send');
        showCroatiaStatus({}, matches ? 'Awaiting status' : 'Awaiting test invoice');
        update();
        scheduleStatus();
    }

    async function request(action) {
        const url = new URL(action === 'link' ? panel.dataset.linkEndpoint : panel.dataset.endpoint, location.href);
        const headers = {Accept: 'application/json', 'X-Vertex-Sandbox-Token': panel.dataset.token};
        const selected = route.value;
        const options = {method: action === 'status' ? 'GET' : 'POST', headers, cache: 'no-store'};
        if (action === 'send') {
            options.body = new URLSearchParams({
                route: selected, senderId: sender?.value.trim() || '', sellerVatId: sellerVat?.value.trim() || '',
                buyerNip: buyerNip?.value.trim() || '', buyerOib: buyerOib?.value.trim() || ''
            });
        } else if (action === 'status') {
            url.searchParams.set('route', selected);
            url.searchParams.set('messageId', latestId);
        } else {
            const data = {route: selected, orderId: order.value.trim(), messageId: message.value.trim()};
            if (selected === 'FRANCE_PEPPOL') {
                options.body = new URLSearchParams(data);
            } else {
                headers['Content-Type'] = 'application/json';
                options.body = JSON.stringify(data);
            }
        }
        busy = true;
        route.disabled = true;
        clearTimeout(timer);
        if (action === 'send') show('sending', 'Submitting');
        if (action === 'link') {
            result.textContent = 'Linking the sandbox invoice...';
            result.hidden = false;
        }
        update();
        try {
            const response = await fetch(url, options);
            const data = await response.json();
            if (response.ok && action === 'send' && data.messageId) {
                latestId = data.messageId;
                latestRoute = selected;
                buyerReference = data.buyerReference;
                submittedSellerEndpoint = data.sellerPeppolEndpoint;
                submittedBuyerEndpoint = data.buyerPeppolEndpoint;
                latestState = 'queued';
                latestLabel = 'Submitted';
                if (message) message.value = latestId;
                deadline = Date.now() + 300000;
                showCroatiaStatus({}, 'Awaiting status');
                show(latestState, latestLabel);
                if (selected === 'CROATIA_B2B') {
                    document.dispatchEvent(new CustomEvent('croatia-sandbox-invoice', {detail: latestId}));
                }
            } else if (response.ok && action === 'status') {
                latestState = data.state;
                latestLabel = (selected === 'POLAND_B2B' || selected === 'CROATIA_B2B') && latestState === 'transmitted'
                    ? 'Transmitted by Vertex' : data.message;
                showCroatiaStatus(data, 'No confirmation returned');
                if (data.terminal === 'true') deadline = 0;
                const notice = latestState === 'transient-error' && selected === 'SLOVAKIA_B2B'
                    ? 'Vertex has not confirmed delivery. Check this message again or view its details in the ecosio TEST Monitor.'
                    : ['error', 'transient-error', 'reported-not-transmitted'].includes(latestState) ? data.message : '';
                show(latestState, latestLabel, notice);
            } else if (action === 'send') {
                deadline = 0;
                show('submission-error', 'Submission unavailable', data.message || 'The sandbox result is unavailable.');
            } else {
                if (action === 'status') deadline = 0;
                result.textContent = data.message || 'The sandbox result is unavailable.';
                result.hidden = false;
            }
        } catch {
            deadline = 0;
            if (action === 'send') {
                show('submission-error', 'Submission unavailable', 'Shopizer could not confirm that Vertex received the invoice.');
            } else {
                result.textContent = 'The sandbox result is unavailable.';
                result.hidden = false;
            }
        } finally {
            busy = false;
            route.disabled = false;
            update();
            scheduleStatus();
        }
    }

    route.addEventListener('change', selectRoute);
    for (const field of [sender, sellerVat, buyerNip, buyerOib, message, order].filter(Boolean)) {
        field.addEventListener('input', update);
        field.addEventListener('keydown', event => {
            if (event.key === 'Enter') event.preventDefault();
        });
    }
    sellerVat?.addEventListener('input', previewSellerEndpoint);
    previewSellerEndpoint();
    if (buyerEndpoint) {
        const dic = buyerEndpoint.dataset.savedBuyerDic.replace(/\s/g, '');
        buyerEndpoint.textContent = validDic(dic) ? `Buyer Peppol endpoint 0245:${dic}` : 'Save a sandbox buyer DIČ.';
    }
    send.addEventListener('click', () => request('send'));
    check.addEventListener('click', () => request('status'));
    link?.addEventListener('click', () => request('link'));
    document.addEventListener('visibilitychange', scheduleStatus);
    selectRoute();
})();
