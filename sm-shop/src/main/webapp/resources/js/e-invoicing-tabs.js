const invoiceCountryTabs = document.getElementById('einvoicing-country-tabs');
const invoiceCountry = document.getElementById('einvoicing-country-tab-value');
const invoiceTestFields = document.getElementById('einvoicing-test-fields');
const invoiceFillButton = document.getElementById('einvoicing-fill-test-fields');
const invoiceFillStatus = document.getElementById('einvoicing-test-fields-status');
const invoiceAllStores = document.getElementById('einvoicing-store');
const invoiceCountryStores = document.querySelectorAll('select[data-store-country]');
let refreshingInvoiceStores = false;

const invoiceTaxTabs = document.querySelector('.tax-section-tabs');
if (invoiceTaxTabs && invoiceCountryTabs) {
    // The tax links can wrap as the available width changes.
    const tabsObserver = new ResizeObserver(() => {
        const height = invoiceTaxTabs.getBoundingClientRect().height;
        invoiceCountryTabs.style.setProperty('--tax-tabs-height', Math.ceil(height) + 'px');

        const activeTab = invoiceCountryTabs.querySelector('.active');
        if (activeTab && invoiceCountryTabs.scrollHeight > invoiceCountryTabs.clientHeight) {
            const center = activeTab.offsetTop + activeTab.offsetHeight / 2;
            invoiceCountryTabs.scrollTop = center - invoiceCountryTabs.clientHeight / 2;
        }
    });
    tabsObserver.observe(invoiceTaxTabs);
    tabsObserver.observe(invoiceCountryTabs);
}

function updateInvoiceStoreOptions(select, stores) {
    const country = select.dataset.storeCountry;
    const selectedId = select.value;
    const openStoreId = invoiceAllStores.dataset.openStoreId;
    const choices = country ? stores.filter(store => store.country?.toUpperCase() === country) : stores;
    const options = choices.map(store => {
        const details = !country && store.country ? `${store.code}, ${store.country}` : store.code;
        return new Option(`${store.name} (${details})`, store.id, String(store.id) === openStoreId);
    });

    if (!options.length) {
        options.push(new Option('No available merchant stores in this country', ''));
    }
    select.replaceChildren(...options);
    if (options.some(option => option.value === selectedId)) {
        select.value = selectedId;
    }
    select.disabled = choices.length === 0;
    const controls = country ? select.closest('.einvoicing-country-store-controls') : select.form;
    controls.querySelector('button[type="submit"]').disabled = select.disabled;
}

async function refreshInvoiceStores() {
    if (!invoiceAllStores || refreshingInvoiceStores) return;
    refreshingInvoiceStores = true;
    try {
        const response = await fetch(invoiceAllStores.dataset.storeListUrl, {cache: 'no-store'});
        if (!response.ok || response.redirected) return;
        const stores = await response.json();
        updateInvoiceStoreOptions(invoiceAllStores, stores);
        invoiceCountryStores.forEach(select => updateInvoiceStoreOptions(select, stores));
    } catch {
        // Keep the displayed choices available if the refresh fails.
    } finally {
        refreshingInvoiceStores = false;
    }
}

function updateInvoiceFillButton() {
    if (!invoiceFillButton) return;
    invoiceFillButton.hidden = invoiceCountry.value !== invoiceTestFields.dataset.country;
    invoiceFillStatus.textContent = '';
}

invoiceCountryTabs?.addEventListener('shown.bs.tab', event => {
    invoiceCountry.value = event.target.dataset.country;
    updateInvoiceFillButton();
    refreshInvoiceStores();
});

document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') refreshInvoiceStores();
});
window.addEventListener('pageshow', event => {
    if (event.persisted) refreshInvoiceStores();
});

const invoiceProfilesButton = document.getElementById('einvoicing-apply-profiles');
invoiceProfilesButton?.addEventListener('click', () => fillInvoiceFields(true));
invoiceFillButton?.addEventListener('click', () => fillInvoiceFields(false));

async function fillInvoiceFields(replaceParties) {
    if (invoiceFillButton.hidden || invoiceCountry.value !== invoiceTestFields.dataset.country) return;
    let count = 0;
    const route = document.getElementById('einvoicing-sandbox-route');
    const selectedRoute = route?.value;
    const profiles = Array.from(document.querySelectorAll('[data-sandbox-profile]'), field => [field, field.value]);
    let confirmed = {};
    if (selectedRoute) {
        invoiceFillButton.disabled = true;
        try {
            const url = new URL(invoiceTestFields.dataset.url, location.href);
            url.searchParams.set('route', selectedRoute);
            for (const [field, value] of profiles) url.searchParams.set(field.name, value);
            const response = await fetch(url, {cache: 'no-store'});
            if (!response.ok || response.redirected) throw new Error();
            confirmed = await response.json();
        } catch {
            invoiceFillStatus.textContent = 'Could not load test values. Reopen the merchant settings and try again.';
            return;
        } finally {
            invoiceFillButton.disabled = false;
        }
        if (profiles.some(([field, value]) => field.value !== value) || route.value !== selectedRoute || invoiceFillButton.hidden || invoiceCountry.value !== invoiceTestFields.dataset.country) return;
    }
    const savedPaymentInvoice = invoiceTestFields.content.querySelector('[data-field="croatia-payment-invoice-id"]')?.dataset.value;
    const fields = replaceParties ? new Map() : new Map(Array.from(invoiceTestFields.content.querySelectorAll('[data-field]'),
        ({dataset}) => [dataset.field, dataset.value]));
    for (const [id, value] of Object.entries(confirmed)) {
        if (replaceParties && !/sender|endpoint|scheme|seller-vat|buyer-oib|buyer-nip|dic|leitweg/i.test(id)) continue;
        if (value) fields.set(id, value);
    }
    // Fill the Dutch scheme and endpoint as a matching pair.
    const sellerPair = ['peppolCheckoutSellerScheme', 'peppolCheckoutSellerEndpoint'];
    const keepSellerPair = !replaceParties && selectedRoute === 'NETHERLANDS_B2G' && sellerPair.some(id => {
        const current = document.getElementById(id)?.value.trim();
        return current && current !== fields.get(id);
    });
    for (const [id, value] of fields) {
        if (keepSellerPair && sellerPair.includes(id)) continue;
        if (!value) continue;
        const field = document.getElementById(id);
        if (!field || field.readOnly || field.disabled || (!replaceParties && (field.value.trim() || field.closest('[hidden]')))) continue;
        if (field instanceof HTMLSelectElement && !Array.from(field.options).some(option => option.value === value)) continue;
        if (field.id === 'croatia-payment-report-id' && savedPaymentInvoice
                && document.getElementById('croatia-payment-invoice-id')?.value.trim().toLowerCase() !== savedPaymentInvoice.toLowerCase()) continue;
        field.value = value;
        field.dispatchEvent(new Event('input', {bubbles: true}));
        field.dispatchEvent(new Event('change', {bubbles: true}));
        count++;
    }
    if (replaceParties) {
        invoiceFillStatus.textContent = count ? 'TEST parties loaded. Check the store tax ID and payment details before saving.' : 'No matching party fields are configured.';
        return;
    }
    invoiceFillStatus.textContent = count ? 'Blank fields filled. Review and save the settings.' : 'No blank fields have a saved or test value.';
    if (keepSellerPair) invoiceFillStatus.textContent += ' Clear both seller endpoint fields to load the TEST pair.';
}
updateInvoiceFillButton();

const estoniaVrblDownload = document.querySelector('[data-estonia-vrbl-guide]');
if (estoniaVrblDownload) {
    const form = estoniaVrblDownload.form;
    const status = document.getElementById('estonia-vrbl-guide-status');

    async function downloadEstoniaVrblGuide() {
        if (estoniaVrblDownload.disabled) return;
        estoniaVrblDownload.disabled = true;
        status.textContent = 'Preparing download…';
        try {
            const fields = new URLSearchParams({storeId: form.elements.namedItem('storeId').value});
            for (const name of ['peppolCheckoutSender', 'peppolCheckoutSellerScheme',
                'peppolCheckoutSellerEndpoint', 'peppolCheckoutPayeeIban']) {
                fields.set(name, form.elements.namedItem(name).value);
            }
            for (const name of ['peppolCheckoutPreview', 'peppolCheckoutSandbox']) {
                fields.set(name, Boolean(form.elements.namedItem(name)?.checked));
            }
            const response = await fetch(estoniaVrblDownload.dataset.estoniaVrblGuide, {
                method: 'POST',
                body: fields
            });
            if (!response.ok || !response.headers.get('Content-Type')?.startsWith('application/zip')) {
                throw new Error('VRBL download unavailable');
            }
            const url = URL.createObjectURL(await response.blob());
            const link = document.createElement('a');
            link.href = url;
            link.download = 'estonia-vrbl-guide.zip';
            document.body.append(link);
            link.click();
            link.remove();
            window.setTimeout(() => URL.revokeObjectURL(url), 1000);
            status.textContent = 'Download ready.';
        } catch {
            status.textContent = 'Could not download the VRBL guide. Review the fields and try again.';
        } finally {
            estoniaVrblDownload.disabled = false;
        }
    }

    estoniaVrblDownload.addEventListener('click', downloadEstoniaVrblGuide);
}
