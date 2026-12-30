$(function () {
    const dialog = document.getElementById('checkout-vat-dialog');
    const field = document.getElementById('customerBillingVatNumber');
    const country = document.querySelector('.billing-country-list');
    if (!dialog?.showModal || !field || !country) return;

    const part = name => dialog.querySelector('[data-vat-' + name + ']');
    const entry = part('entry');
    const number = entry.elements.number;
    const validate = entry.querySelector('[type="submit"]');
    const review = part('review');
    const status = part('status');
    const details = part('details');
    const confirm = part('confirm');
    const remove = part('remove');
    const regions = new Intl.DisplayNames(document.documentElement.lang || 'en', { type: 'region' });
    const prefixes = new Set('AT BE BG CH CY CZ DE DK EE EL ES FI FR GB GR HR HU IE IS IT LT LU LV MT NL NO PL PT RO SE SI SK XI'.split(' '));
    let lookup;
    let validatedNumber;

    const compact = value => value.toUpperCase().replace(/[\s.-]/g, '');

    function showCountry() {
        const prefix = compact(number.value).slice(0, 2);
        const region = { EL: 'GR', XI: 'GB' }[prefix] || prefix;
        const flag = part('flag');
        const label = document.getElementById('checkout-vat-country');
        const recognized = prefixes.has(prefix);
        flag.hidden = !recognized;
        if (recognized) {
            flag.src = dialog.dataset.flagDirectory + region.toLowerCase() + '.png';
        }
        label.textContent = recognized ? (prefix === 'XI' ? 'Northern Ireland' : regions.of(region)) + ' · ' + prefix
            : 'Include the two-letter country prefix if your VAT number has one.';
    }

    function showStatus(message, verdict = '') {
        status.textContent = message;
        status.dataset.verdict = verdict;
    }

    function showEntry() {
        entry.hidden = false;
        review.hidden = true;
        validatedNumber = undefined;
        number.readOnly = false;
        number.setCustomValidity('');
        showStatus('');
        showCountry();
        number.focus();
    }

    function appendResponse(parent, value) {
        if (value !== null && typeof value === 'object') {
            const rows = document.createElement('dl');
            for (const [key, item] of Object.entries(value)) {
                const row = document.createElement('div');
                const label = document.createElement('dt');
                const content = document.createElement('dd');
                const title = key.replace(/[_-]+/g, ' ').replace(/([a-z])([A-Z])/g, '$1 $2');
                label.textContent = Array.isArray(value) ? 'Item ' + (Number(key) + 1) : title.charAt(0).toUpperCase() + title.slice(1);
                appendResponse(content, item);
                row.append(label, content);
                rows.append(row);
            }
            parent.append(rows.childElementCount ? rows : document.createTextNode(Array.isArray(value) ? 'Empty list' : 'Empty object'));
            return;
        }
        parent.textContent = value === true ? 'Yes' : value === false ? 'No' : value === null ? '—' : value === '' ? '(empty)' : String(value);
    }

    function openDialog() {
        if (!field.readOnly || field.disabled || dialog.open) return;
        number.value = field.value;
        remove.hidden = !field.value;
        dialog.showModal();
        showEntry();
    }

    function updateFieldMode() {
        const buyer = document.getElementById('peppol-invoice-buyer');
        const localInvoice = buyer?.dataset.country === country.value;
        const authority = document.getElementById('invoice-buyer-authority')?.checked;
        const localIdentifier = localInvoice && (
            ['AE', 'AU', 'IT', 'JP', 'RS'].includes(country.value) ||
            (country.value === 'ES' && authority) ||
            (buyer.dataset.profile === 'true' && !prefixes.has(country.value))
        );
        field.readOnly = Boolean(country.value && country.value !== 'US' && !localIdentifier);
        if (field.readOnly) {
            field.setAttribute('aria-haspopup', 'dialog');
        } else {
            field.removeAttribute('aria-haspopup');
        }
        if (dialog.open) dialog.close();
    }

    function applyVat(value) {
        if (field.disabled || !field.readOnly) return;
        field.value = value;
        dialog.close();
        field.dispatchEvent(new Event('input', { bubbles: true }));
        field.dispatchEvent(new Event('change', { bubbles: true }));
    }

    field.addEventListener('click', openDialog);
    field.addEventListener('keydown', event => {
        if (field.readOnly && (event.key === 'Enter' || event.key === ' ')) {
            event.preventDefault();
            openDialog();
        }
    });
    $(country).on('change', updateFieldMode);
    $('input[name="customer.billing.buyerType"]').on('change', updateFieldMode);
    updateFieldMode();

    part('close').addEventListener('click', () => dialog.close());
    dialog.addEventListener('close', () => {
        lookup?.abort();
        lookup = undefined;
        validate.disabled = false;
        field.focus();
    });
    number.addEventListener('input', () => {
        number.setCustomValidity('');
        showCountry();
    });
    part('edit').addEventListener('click', showEntry);
    remove.addEventListener('click', () => applyVat(''));
    confirm.addEventListener('click', () => {
        if (validatedNumber) applyVat(validatedNumber);
    });

    entry.addEventListener('submit', async event => {
        event.preventDefault();
        const submitted = compact(number.value);
        if (!/^[A-Z0-9]{3,40}$/.test(submitted)) {
            number.setCustomValidity('Enter a VAT number with 3–40 letters or digits.');
            number.reportValidity();
            return;
        }
        if (lookup) return;
        const request = new AbortController();
        lookup = request;
        validate.disabled = true;
        number.readOnly = true;
        showStatus('Checking VAT number…');

        let result;
        try {
            const response = await fetch(dialog.dataset.validationUrl, {
                method: 'POST',
                body: new URLSearchParams({ number: submitted, country: country.value }),
                signal: request.signal
            });
            result = response.ok ? await response.json() : null;
        } catch {
            result = null;
        }
        if (lookup !== request || !dialog.open) return;
        lookup = undefined;
        validate.disabled = false;
        number.readOnly = false;
        validatedNumber = result?.valid === true ? result.number : undefined;
        const invalid = result?.valid === false;
        showStatus(validatedNumber ? 'VAT number validated' : invalid ? 'VAT number could not be validated'
            : 'VAT validation is unavailable. Edit the number to try again.', validatedNumber ? 'valid' : invalid ? 'invalid' : '');
        part('reviewed-number').textContent = validatedNumber || submitted;
        const response = part('response');
        response.replaceChildren();
        details.hidden = result?.details == null && !result?.status;
        details.open = true;
        if (!details.hidden) {
            appendResponse(response, { 'HTTP status': result.status, response: result.details });
        }
        entry.hidden = true;
        confirm.hidden = !validatedNumber;
        review.hidden = false;
        document.getElementById('checkout-vat-review-title').focus();
    });
});
