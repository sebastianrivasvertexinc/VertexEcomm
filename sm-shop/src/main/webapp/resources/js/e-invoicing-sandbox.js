(() => {
    const panel = document.getElementById('einvoicing-sandbox');
    if (!panel) return;
    const country = panel.closest('.einvoicing-country');
    const inputs = country.querySelector('[data-sandbox-inputs]');
    const route = inputs.querySelector('[data-sandbox-route]');
    const profiles = inputs.querySelectorAll('[data-sandbox-profile]');
    const flow = panel.querySelector('[data-profile-flow]');
    function showFlow() {
        if (flow) flow.textContent = Array.from(profiles, field => field.selectedOptions[0].textContent.trim()).join(' \u2192 ');
    }
    profiles.forEach(field => field.addEventListener('change', showFlow));
    showFlow();
    const sender = inputs.querySelector('[data-sandbox-sender]');
    const sellerVat = inputs.querySelector('[data-sandbox-seller-vat]');
    const buyerNip = inputs.querySelector('[data-sandbox-buyer-nip]');
    const buyerOib = inputs.querySelector('[data-sandbox-buyer-oib]');
    const sellerEndpoint = inputs.querySelector('[data-sandbox-seller-endpoint]');
    const buyerEndpoint = inputs.querySelector('[data-sandbox-buyer-endpoint]');
    const sellerDic = country.querySelector('#slovakia-seller-dic');
    const buyerDic = country.querySelector('#slovakia-sandbox-buyer-dic');
    const submittedSeller = panel.querySelector('[data-sandbox-submitted-seller]');
    const submittedBuyer = panel.querySelector('[data-sandbox-submitted-buyer]');
    const message = inputs.querySelector('[data-sandbox-message]');
    const order = inputs.querySelector('[data-sandbox-order]');
    const send = panel.querySelector('[data-sandbox-send]');
    const download = country.querySelector('[data-sandbox-vrbl]');
    const downloadResult = country.querySelector('[data-sandbox-vrbl-result]');
    const documentsCheck = panel.querySelector('[data-sandbox-documents-check]');
    const documentsDownload = panel.querySelector('[data-sandbox-documents-download]');
    const documentsResult = panel.querySelector('[data-sandbox-documents-result]');
    const check = panel.querySelector('[data-sandbox-status]');
    const link = inputs.querySelector('[data-sandbox-link]');
    const card = panel.querySelector('[data-invoice-transmission]');
    const badge = panel.querySelector('[data-sandbox-badge]');
    const routeLabel = panel.querySelector('[data-sandbox-route-label]');
    const recipient = panel.querySelector('[data-transmission-recipient]');
    const result = panel.querySelector('[data-sandbox-result]');
    const reference = panel.querySelector('[data-sandbox-reference]');
    const metadata = panel.querySelector('[data-sandbox-message-meta]');
    const croatia = panel.querySelector('[data-croatia-status]');
    const reportingHint = croatia?.querySelector('[data-e-reporting-next]');
    let paymentStatus;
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
        send.disabled = busy || (route.value === 'POLAND_B2B' && !buyerNip.value.trim()) || (route.value === 'CROATIA_B2B' && !buyerOib.value.trim());
        download.disabled = busy;
        inputs.querySelectorAll("[data-nl-sample]").forEach(field => { field.disabled = busy; });
        documentsDownload.disabled = busy || !matches;
        if (documentsCheck) documentsCheck.disabled = documentsDownload.disabled;
        if (sellerVat) sellerVat.readOnly = busy;
        check.disabled = busy || !matches;
        if (sender) sender.readOnly = busy;
        if (buyerNip) buyerNip.readOnly = busy;
        if (buyerOib) buyerOib.readOnly = busy;
        if (link) link.disabled = busy || route.value === 'FRANCE_B2G' || !/^[1-9]\d{0,18}$/.test(order.value.trim())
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
            ['[data-e-reporting]', paymentStatus?.acknowledgement || data.eReporting]
        ]) {
            const field = croatia.querySelector(selector);
            const label = status || fallback;
            if (field.textContent !== label) field.textContent = label;
        }
        if (reportingHint) {
            reportingHint.hidden = !data.fiscalisation?.startsWith('Accepted by Croatian Tax Administration') || Boolean(paymentStatus);
        }
    }

    function validDic(value) {
        return /^[1-7]\d{9}$/.test(value) && Number(value) % 11 === 0;
    }

    function previewSlovakEndpoints() {
        if (!sellerEndpoint) return;
        const override = sellerVat.value.replace(/\s/g, '').toUpperCase().replace(/^SK/, '');
        const seller = override || sellerDic.value.replace(/\s/g, '');
        const buyer = buyerDic.value.replace(/\s/g, '');
        sellerEndpoint.textContent = validDic(seller)
            ? `Seller Peppol endpoint 0245:${seller}`
            : 'Enter a valid seller DIČ or VAT override.';
        buyerEndpoint.textContent = validDic(buyer) ? `Buyer Peppol endpoint 0245:${buyer}` : 'Enter a valid sandbox buyer DIČ.';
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

    // Display examples only. The sandbox profile controls delivery.
    const exampleCompanies = {
        FRANCE_PEPPOL: 'Ateliers du Valmont SAS',
        FRANCE_CHECKOUT: 'Ateliers du Valmont SAS',
        GERMANY_B2B: 'Lindenhafen Technik GmbH',
        BELGIUM_B2B: 'Kempenveld Handel BV',
        SLOVAKIA_B2G: 'Synthetic Public Authority',
        SLOVAKIA_B2B: 'Tatranský Dvor s.r.o.',
        POLAND_B2B: 'Bursztynowy Szlak Sp. z o.o.',
        CROATIA_B2B: 'Jadranski Most d.o.o.',
        SPAIN_B2B: 'Suministros Valle Claro S.L.',
        UAE_B2B: 'Dune Harbour Trading LLC',
        JAPAN_B2B: '青葉みなと商事株式会社',
        MALAYSIA_B2B: 'Meranti Bay Trading Sdn. Bhd.',
        ROMANIA_B2B: 'Atelierul Valea Verde SRL',
        SAUDI_ARABIA_B2B: 'Najd Oasis Trading LLC',
        SERBIA_B2B: 'Dunavska Luka Trgovina d.o.o.',
        MEXICO_B2B: 'COMPRADOR DE PRUEBA'
    };

    const exampleAuthorities = {
        FRANCE_B2G: 'Ville de Paris',
        GERMANY_B2G: 'Land Berlin',
        POLAND_B2G: 'Miasto Stołeczne Warszawa',
        BELGIUM_B2G: 'Stad Antwerpen',
        CROATIA_B2G: 'Grad Rijeka',
        SPAIN_B2G: 'Ayuntamiento de Madrid',
        SLOVENIA_B2G: 'Mestna občina Ljubljana',
        DENMARK_B2G: 'Københavns Kommune',
        ESTONIA_B2G: 'Tartu Linnavalitsus',
        FINLAND_B2G: 'Helsingin kaupunki',
        LITHUANIA_B2G: 'Vilniaus miesto savivaldybės administracija',
        NORWAY_B2G: 'Oslo kommune',
        UK_B2G: 'Scottish Government',
        AUSTRALIA_B2G: 'Australian Federal Police',
        IRELAND_B2G: 'Health Service Executive',
        UAE_B2G: 'Dubai Department of Economy and Tourism',
        GREECE_B2G: 'Example public authority',
        MEXICO_B2G: 'AUTORIDAD DE PRUEBA',
        ICELAND_B2B: 'TEST business buyer',
        ICELAND_B2G: 'TEST public authority',
        LATVIA_B2G: 'Rīgas valstspilsētas pašvaldība',
        LUXEMBOURG_B2G: 'Ville de Luxembourg',
        ITALY_B2B: 'Example Italian business',
        ITALY_B2G: 'Example Italian public authority',
        JAPAN_B2G: '伊勢崎市',
        MALAYSIA_B2G: 'Lembaga Tabung Haji',
        NETHERLANDS_B2G: 'Example public authority',
        PORTUGAL_B2G: 'Município de Lisboa',
        ROMANIA_B2G: 'Agenția pentru Monitorizarea și Evaluarea Performanțelor Întreprinderilor Publice',
        SAUDI_ARABIA_B2G: 'وزارة الصحة',
        SWEDEN_B2G: 'Example public authority'
    };

    function selectRoute(resetMessage) {
        inputs.querySelectorAll('[data-sandbox-config-route]').forEach(fieldset => {
            fieldset.hidden = fieldset.dataset.sandboxConfigRoute !== route.value;
        });
        const matches = latestId && latestRoute === route.value;
        if (resetMessage) {
            documentsResult.hidden = true;
            downloadResult.hidden = true;
            const status = country.querySelector('#einvoicing-test-fields-status');
            if (status) status.textContent = '';
        }
        routeLabel.textContent = route.selectedOptions[0].textContent.trim();
        const government = ['FRANCE_B2G', 'CROATIA_B2G', 'POLAND_B2G'].includes(route.value);
        for (const field of [sender, sellerVat, buyerOib, buyerNip]) {
            if (field) field.closest('.col-md-6').hidden = government;
        }
        if (croatia) {
            country.querySelectorAll('[data-croatia-workflow]').forEach(section => {
                section.hidden = section.dataset.croatiaWorkflow !== route.value;
            });
            croatia.hidden = government;
            country.querySelector('[data-croatia-payment]').hidden = government;
        }
        if (croatia || buyerNip) {
            panel.querySelectorAll('[data-sandbox-documents] h3, [data-sandbox-documents] p.form-text:not([role]), [data-sandbox-documents-check]')
                .forEach(field => { field.hidden = government; });
        }
        if (link) link.closest('fieldset').hidden = route.value === 'FRANCE_B2G';
        if (recipient) {
            const authority = exampleAuthorities[route.value];
            const company = exampleCompanies[route.value];
            recipient.previousElementSibling.textContent = authority ? 'Example recipient' : 'Recipient';
            recipient.textContent = authority || (company ? `${company} (Example)` : 'Test buyer');
        }
        if (message) {
            if (resetMessage) message.value = matches ? latestId : route.value === message.dataset.savedRoute ? message.defaultValue : '';
            else if (!message.value && matches) message.value = latestId;
        }
        show(matches ? latestState : 'ready', matches ? latestLabel : 'Ready to send');
        showCroatiaStatus({}, matches ? 'Awaiting status' : 'Awaiting test invoice');
        update();
        scheduleStatus();
    }

    async function saveDownload(response, filename) {
        const objectUrl = URL.createObjectURL(await response.blob());
        const link = document.createElement('a');
        link.href = objectUrl;
        link.download = filename;
        link.click();
        setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
    }

    async function readDocuments(downloadArchive) {
        const url = new URL(panel.dataset.documentsEndpoint, location.href);
        url.searchParams.set('route', route.value);
        url.searchParams.set('messageId', latestId);
        url.searchParams.set('download', downloadArchive);
        busy = true;
        route.disabled = true;
        clearTimeout(timer);
        update();
        documentsResult.hidden = false;
        documentsResult.textContent = 'Checking message documents…';
        try {
            const response = await fetch(url, {cache: 'no-store', headers: {
                Accept: downloadArchive ? 'application/zip, application/json' : 'application/json',
                'X-Vertex-Sandbox-Token': panel.dataset.token
            }});
            if (downloadArchive && response.ok && response.headers.get('Content-Type')?.startsWith('application/zip')) {
                await saveDownload(response, route.value.toLowerCase().replaceAll('_', '-') + '-' + latestId + '.zip');
                documentsResult.textContent = 'Message documents downloaded.';
            } else {
                const data = await response.json();
                documentsResult.textContent = data.fiscalFolio ? `Certified CFDI fiscal folio ${data.fiscalFolio}.` : data.message;
            }
        } catch {
            documentsResult.textContent = 'Message documents could not be retrieved.';
        } finally {
            busy = false;
            route.disabled = false;
            update();
            scheduleStatus();
        }
    }

    async function request(action) {
        const endpoint = action === 'link' ? panel.dataset.linkEndpoint
            : action === 'download' ? panel.dataset.vrblEndpoint : panel.dataset.endpoint;
        const url = new URL(endpoint, location.href);
        const headers = {Accept: action === 'download' ? 'application/xml, application/json' : 'application/json',
            'X-Vertex-Sandbox-Token': panel.dataset.token};
        const selected = route.value;
        const options = {method: action === 'status' ? 'GET' : 'POST', headers, cache: 'no-store'};
        if (action === 'send' || action === 'download') {
            options.body = new URLSearchParams({
                route: selected,
                senderId: sender?.closest('[hidden]') ? '' : sender?.value.trim() || '',
                sellerVatId: sellerVat?.closest('[hidden]') ? '' : sellerVat?.value.trim() || '',
                buyerNip: selected === 'POLAND_B2B' ? buyerNip.value.trim() : '',
                buyerOib: selected === 'CROATIA_B2B' ? buyerOib.value.trim() : ''
            });
            for (const field of profiles) options.body.set(field.name, field.value);
            if (selected === 'NETHERLANDS_B2G') {
                for (const field of inputs.querySelectorAll('[data-nl-sample]')) {
                    options.body.set(field.name, field.value.trim());
                }
            }
            for (const field of country.querySelectorAll('.einvoicing-inputs input[type="text"][name]:not([data-nl-sample])')) {
                if (!field.closest('[hidden]')) options.body.set(field.name, field.value.trim());
            }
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
        if (action === 'send') {
            documentsResult.hidden = true;
            show('sending', 'Submitting');
        }
        if (action === 'download') downloadResult.hidden = true;
        if (action === 'link') {
            result.textContent = 'Linking the sandbox invoice...';
            result.hidden = false;
        }
        update();
        try {
            const response = await fetch(url, options);
            if (action === 'download') {
                if (!response.ok || !response.headers.get('Content-Type')?.includes('application/xml')) {
                    const data = await response.json().catch(() => ({}));
                    throw new Error(data.message || 'The VRBL example could not be downloaded.');
                }
                const name = selected === 'NETHERLANDS_B2G'
                    ? 'netherlands-b2g-ubl-' + options.body.get('nlUblVersion') + '-payment-' + options.body.get('nlPaymentMeans')
                    : selected.toLowerCase().replaceAll('_', '-');
                await saveDownload(response, name + '-vrbl-example.xml');
                return;
            }
            const data = await response.json();
            if (response.ok && action === 'send' && data.messageId) {
                paymentStatus = undefined;
                latestId = data.messageId;
                latestRoute = selected;
                if (selected === 'NETHERLANDS_B2G') {
                    const submitted = panel.querySelector('[data-nl-submitted]');
                    submitted.textContent = 'Submitted UBL ' + options.body.get('nlUblVersion') + ' with '
                        + inputs.querySelector('#nlPaymentMeans').selectedOptions[0].textContent;
                    submitted.hidden = false;
                }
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
                let workflowState = latestState;
                if (selected === 'CROATIA_B2B') {
                    const delivery = data.buyerDelivery;
                    if (delivery === 'AS4 returned a delivery error') {
                        workflowState = 'reported-not-transmitted';
                    } else if (latestState === 'transmitted' && !delivery?.startsWith('Buyer access point')
                        && !delivery?.startsWith('Transmitted to buyer access point')) {
                        workflowState = 'awaiting-recipient';
                    }
                }
                show(workflowState, latestLabel, notice);
            } else if (action === 'send') {
                deadline = 0;
                show('submission-error', 'Submission unavailable', data.message || 'The sandbox result is unavailable.');
            } else {
                if (action === 'status') deadline = 0;
                result.textContent = data.message || 'The sandbox result is unavailable.';
                result.hidden = false;
            }
        } catch (error) {
            if (action === 'download') {
                downloadResult.textContent = error.message;
                downloadResult.hidden = false;
                return;
            }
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

    route.addEventListener('change', () => selectRoute(true));
    route.form.addEventListener('formdata', event => {
        if (route.disabled) event.formData.set(route.name, route.value);
    });
    for (const field of [sender, sellerVat, buyerNip, buyerOib, message, order].filter(Boolean)) {
        field.addEventListener('input', update);
        field.addEventListener('keydown', event => {
            if (event.key === 'Enter') event.preventDefault();
        });
    }
    for (const field of [sellerVat, sellerDic, buyerDic].filter(Boolean)) {
        field.addEventListener('input', previewSlovakEndpoints);
    }
    previewSlovakEndpoints();
    send.addEventListener('click', () => request('send'));
    download.addEventListener('click', () => request('download'));
    documentsCheck?.addEventListener('click', () => readDocuments(false));
    documentsDownload.addEventListener('click', () => readDocuments(true));
    check.addEventListener('click', () => request('status'));
    link?.addEventListener('click', () => request('link'));
    document.addEventListener('croatia-sandbox-payment-status', ({detail}) => {
        if (!croatia || latestRoute !== 'CROATIA_B2B' || detail.invoiceId.toLowerCase() !== latestId?.toLowerCase()) return;
        paymentStatus = detail;
        croatia.querySelector('[data-e-reporting]').textContent = detail.acknowledgement;
        if (reportingHint) reportingHint.hidden = true;
    });
    document.addEventListener('visibilitychange', scheduleStatus);
    selectRoute(false);
})();
