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

    const zonePlaceholder = zone.options[0];

    function showRegions(options) {
        const hasZones = options.length > 0;
        zone.replaceChildren(zonePlaceholder, ...options.map(option => new Option(option.name, option.code)));
        zone.value = '';
        zone.disabled = zone.hidden = !hasZones;
        province.disabled = province.hidden = hasZones;
    }

    async function loadRegions() {
        const request = ++zoneRequest;
        const countryCode = country.value;
        resolvedCountry = countryCode;
        updateTaxIdentifierLabel();
        zoneStatus.hidden = true;
        province.value = '';
        showRegions([]);
        if (vatDefaulted) vat.value = vatDefaults.get(countryCode) || '';
        loadingZones = Boolean(countryCode);
        updateSaveButton();
        if (!countryCode) return;
        try {
            const result = await post(workspace.dataset.zonesUrl, { countryCode });
            if (request !== zoneRequest) return;
            if (result.status !== 0) throw new Error(workspace.dataset.requestFailed);
            showRegions(result.data || []);
        } catch {
            if (request !== zoneRequest) return;
            zoneStatus.textContent = workspace.dataset.zonesFailed;
            zoneStatus.hidden = false;
        } finally {
            if (request === zoneRequest) {
                loadingZones = false;
                updateSaveButton();
            }
        }
    }

    country.addEventListener('change', loadRegions);

    const form = workspace.querySelector('#store-settings-form');
    const code = form.querySelector('input[name="code"]');
    const codeStatus = form.querySelector('#checkCodeStatus');
    let confirmedCode = form.elements.id.value ? code.value : '';
    code.addEventListener('input', () => { codeStatus.hidden = true; });
    form.addEventListener('submit', async event => {
        if (country.value !== resolvedCountry) {
            event.preventDefault();
            await loadRegions();
            return;
        }
        if (loadingZones || checkingCode) {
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

    const directorySearch = workspace.querySelector('[data-store-directory-search]');
    if (directorySearch) {
        const input = directorySearch.querySelector('input');
        const list = workspace.querySelector('#store-directory-list');
        const emptyMessage = workspace.querySelector('[data-store-directory-empty]');
        const entries = Array.from(list.children, row => ({
            row,
            text: row.querySelector('.store-directory-entry').textContent.toLocaleLowerCase().replace(/\s+/g, ' ')
        }));

        function showMatchingStores() {
            const searchTerms = input.value.toLocaleLowerCase().trim().split(/\s+/).filter(Boolean);
            for (const { row, text } of entries) {
                row.hidden = !searchTerms.every(term => text.includes(term));
            }
            emptyMessage.hidden = entries.some(({ row }) => !row.hidden);
            const selected = searchTerms.length === 0 && list.querySelector('.is-selected');
            list.scrollTop = selected ? Math.max(0, selected.offsetTop - list.clientHeight + selected.offsetHeight) : 0;
        }

        directorySearch.hidden = false;
        input.addEventListener('input', showMatchingStores);
        showMatchingStores();
    }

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
