(() => {
    const workspace = document.querySelector('[data-store-workspace]');
    if (!workspace) return;

    async function post(url, fields) {
        const body = new URLSearchParams(fields);
        if (workspace.dataset.csrfName) {
            body.set(workspace.dataset.csrfName, workspace.dataset.csrfToken);
        }
        const response = await fetch(url, { method: 'POST', body });
        if (!response.ok) throw new Error(workspace.dataset.requestFailed);
        return (await response.json()).response;
    }

    const country = workspace.querySelector('#store-country');
    const vat = workspace.querySelector('#store-vat-number');
    const vatLabel = workspace.querySelector('#store-vat-label');
    const vatHelp = workspace.querySelector('#store-vat-help');
    const vatDefaults = new Map(Array.from(workspace.querySelector('#store-vat-defaults').content.children,
        option => [option.dataset.country, option.dataset.vat]));
    let vatDefaulted = vat.dataset.defaulted === 'true';
    vat.addEventListener('input', () => { vatDefaulted = !vat.value.trim(); });
    const zone = workspace.querySelector('#store-zone');
    const province = workspace.querySelector('#storestateprovince');
    const zoneStatus = workspace.querySelector('[data-zones-status]');
    const save = workspace.querySelector('#store-save');
    let resolvedCountry = country.value;
    let zoneRequest = 0;
    let loadingZones = false;
    let checkingCode = false;

    function updateTaxIdentifierLabel() {
        const isUsStore = country.value === 'US';
        const isCroatianStore = country.value === 'HR';
        vatLabel.textContent = isUsStore ? 'IRS FEIN / EIN' : (isCroatianStore ? 'Croatian VAT ID (HR + OIB)' : 'VAT number');
        vatHelp.textContent = isUsStore ? vatHelp.dataset.einHelp : (isCroatianStore ? vatHelp.dataset.croatianVatHelp : vatHelp.dataset.vatHelp);
    }

    updateTaxIdentifierLabel();

    function updateSaveButton() {
        if (save) save.disabled = loadingZones || checkingCode;
    }

    country.addEventListener('change', async () => {
        const request = ++zoneRequest;
        const countryCode = country.value;
        updateTaxIdentifierLabel();
        zoneStatus.hidden = true;
        loadingZones = true;
        updateSaveButton();
        try {
            const result = await post(workspace.dataset.zonesUrl, { countryCode });
            if (request !== zoneRequest) return;
            if (result.status !== 0) throw new Error(workspace.dataset.requestFailed);
            const options = result.data || [];
            const hasZones = options.length > 0;
            zone.replaceChildren(...options.map(option => new Option(option.name, option.code)));
            province.value = '';
            zone.disabled = zone.hidden = !hasZones;
            province.disabled = province.hidden = hasZones;
            if (vatDefaulted) vat.value = vatDefaults.get(countryCode) || '';
            resolvedCountry = countryCode;
        } catch (error) {
            if (request !== zoneRequest) return;
            country.value = resolvedCountry;
            updateTaxIdentifierLabel();
            zoneStatus.textContent = workspace.dataset.requestFailed;
            zoneStatus.hidden = false;
        } finally {
            if (request === zoneRequest) {
                loadingZones = false;
                updateSaveButton();
            }
        }
    });

    const form = workspace.querySelector('#store-settings-form');
    const code = form.querySelector('input[name="code"]');
    const codeStatus = form.querySelector('#checkCodeStatus');
    let confirmedCode = form.elements.id.value ? code.value : '';
    code.addEventListener('input', () => { codeStatus.hidden = true; });
    form.addEventListener('submit', async event => {
        if (loadingZones || checkingCode || country.value !== resolvedCountry) {
            event.preventDefault();
            return;
        }
        if (code.value === confirmedCode) return;
        event.preventDefault();
        const candidate = code.value;
        checkingCode = true;
        updateSaveButton();
        try {
            const result = await post(workspace.dataset.codeUrl, { code: candidate });
            if (code.value !== candidate) return;
            if (result.status === 9999) {
                confirmedCode = candidate;
                checkingCode = false;
                updateSaveButton();
                form.requestSubmit();
                return;
            }
            codeStatus.textContent = result.status === 9998 ? workspace.dataset.codeTaken : workspace.dataset.requestFailed;
            codeStatus.hidden = false;
            code.focus();
        } catch (error) {
            codeStatus.textContent = workspace.dataset.requestFailed;
            codeStatus.hidden = false;
        } finally {
            checkingCode = false;
            updateSaveButton();
        }
    });

    const directoryStatus = workspace.querySelector('[data-directory-status]');
    workspace.querySelectorAll('[data-remove-store]').forEach(button => {
        button.addEventListener('click', async () => {
            const confirmation = workspace.dataset.confirmRemove.replace(/\{([01])\}/g,
                (_, position) => position === '0' ? button.dataset.storeName : button.dataset.storeCode);
            if (!window.confirm(confirmation)) return;
            button.disabled = true;
            directoryStatus.hidden = true;
            try {
                const result = await post(workspace.dataset.removeUrl, { storeId: button.dataset.removeStore });
                if (result.status !== 9999) throw new Error(result.statusMessage || workspace.dataset.requestFailed);
                window.location.assign(workspace.dataset.storeUrl);
            } catch (error) {
                directoryStatus.textContent = error.message;
                directoryStatus.hidden = false;
                button.disabled = false;
            }
        });
    });
})();
