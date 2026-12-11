(() => {
    const form = document.getElementById('registrationForm');
    if (!form) {
        return;
    }

    const country = document.getElementById('registration_country');
    const zone = document.getElementById('customer_zones');
    const state = document.getElementById('hidden_zones');
    const regionLabel = document.getElementById('registration-region-label');
    const email = document.getElementById('emailAddress');
    const username = document.getElementById('userName');
    const password = document.getElementById('password');
    const confirmation = document.getElementById('passwordAgain');
    const submit = document.getElementById('submitRegistration');
    let pendingZones;

    function setRegionField(useZone) {
        $(zone).toggle(useZone);
        $(state).toggle(!useZone);
        zone.disabled = !useZone;
        zone.required = useZone;
        state.disabled = useZone;
        state.required = !useZone;
        regionLabel.htmlFor = useZone ? zone.id : state.id;
        submit.disabled = false;
    }

    function loadRegions(selectedZone) {
        pendingZones?.abort();
        if (!country.value) {
            setRegionField(false);
            return;
        }

        submit.disabled = true;
        pendingZones = getZones(country.value, selectedZone,
            () => setRegionField(zone.options.length > 0 && $(zone).is(':visible')));
        pendingZones.fail((request, status) => {
            if (status !== 'abort') {
                setRegionField(false);
            }
        });
    }

    function checkPassword() {
        confirmation.setCustomValidity(confirmation.value && confirmation.value !== password.value
            ? form.dataset.passwordMismatch : '');
    }

    country.addEventListener('change', () => {
        state.value = '';
        loadRegions('');
    });
    password.addEventListener('input', checkPassword);
    confirmation.addEventListener('input', checkPassword);
    form.addEventListener('submit', event => {
        checkPassword();
        if (submit.disabled || !form.reportValidity()) {
            event.preventDefault();
        } else if (form.dataset.emailAccount === 'true') {
            username.value = email.value.trim();
        }
    });
    loadRegions(zone.dataset.currentZone);
})();
