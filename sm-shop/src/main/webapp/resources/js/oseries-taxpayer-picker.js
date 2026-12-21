(function () {
    'use strict';

    var settings = document.getElementById('oseries-routing-taxpayer');
    if (!settings) return;

    var query = settings.querySelector('#oseries-taxpayer-query');
    var find = settings.querySelector('#oseries-find-taxpayers');
    var spinner = settings.querySelector('#oseries-taxpayer-spinner');
    var results = settings.querySelector('#oseries-taxpayer-results');
    var choice = settings.querySelector('#oseries-taxpayer-choice');
    var taxpayerId = settings.querySelector('#oseriesTaxpayerId');
    var selection = settings.querySelector('#taxpayer-selection');
    var status = settings.querySelector('#oseries-taxpayer-status');

    find.addEventListener('click', async function () {
        find.disabled = true;
        spinner.hidden = false;
        results.hidden = true;
        status.textContent = 'Looking up taxpayers in O Series…';
        try {
            var response = await fetch(settings.dataset.taxpayersUrl + '?query=' + encodeURIComponent(query.value.trim()), {
                headers: {'X-Requested-With': 'XMLHttpRequest'}
            });
            if (!(response.headers.get('content-type') || '').includes('application/json')) {
                throw new Error('Refresh this page and try again.');
            }
            var result = await response.json();
            if (!response.ok) throw new Error(result.message || 'The taxpayer lookup failed.');
            choice.replaceChildren(new Option('Select a taxpayer', ''));
            choice.options[0].disabled = true;
            result.taxpayers.forEach(function (taxpayer) {
                var label = taxpayer.code + (taxpayer.name ? ' · ' + taxpayer.name : '');
                var option = new Option(label, taxpayer.id);
                option.disabled = !taxpayer.code;
                choice.add(option);
            });
            results.hidden = !result.taxpayers.length;
            status.textContent = result.truncated ? 'Enter an exact code or name to narrow the list.'
                : result.taxpayers.length ? 'Choose a taxpayer, then save taxpayer and routing.'
                    : 'No active taxpayer matched. Clear the search to browse.';
        } catch (error) {
            status.textContent = error.message;
        } finally {
            spinner.hidden = true;
            find.disabled = false;
        }
    });

    query.addEventListener('keydown', function (event) {
        if (event.key === 'Enter') {
            event.preventDefault();
            find.click();
        }
    });

    settings.closest('form').addEventListener('reset', function () {
        results.hidden = true;
        status.textContent = '';
    });

    choice.addEventListener('change', function () {
        if (!choice.value) return;
        taxpayerId.value = choice.value;
        selection.value = choice.selectedOptions[0].text;
        taxpayerId.dispatchEvent(new Event('change', {bubbles: true}));
        status.textContent = 'Taxpayer selected. Save taxpayer and routing to apply it.';
    });
}());
