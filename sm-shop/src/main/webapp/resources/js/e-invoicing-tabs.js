const invoiceCountryTabs = document.getElementById('einvoicing-country-tabs');
invoiceCountryTabs?.addEventListener('shown.bs.tab', event => {
    document.getElementById('einvoicing-country-tab-value').value = event.target.dataset.country;
});
