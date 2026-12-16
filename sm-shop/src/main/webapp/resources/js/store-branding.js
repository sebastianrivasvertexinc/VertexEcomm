(() => {
    const branding = document.querySelector('#store-branding');
    const remove = branding?.querySelector('[data-remove-branding-logo]');
    if (!remove) return;

    remove.addEventListener('click', async () => {
        const error = branding.querySelector('[data-branding-remove-error]');
        const saved = branding.querySelector('[data-branding-saved]');
        const body = new URLSearchParams();
        if (branding.dataset.csrfName) {
            body.set(branding.dataset.csrfName, branding.dataset.csrfValue);
        }
        remove.disabled = true;
        error.hidden = true;
        saved.hidden = true;
        branding.querySelector('[data-branding-error]').hidden = true;

        try {
            const response = await fetch(remove.dataset.removeBrandingLogo, { method: 'POST', body });
            if (!response.ok || (await response.json()).response.status !== 0) {
                error.hidden = false;
                return;
            }
            branding.querySelector('[data-branding-logo]').remove();
            branding.querySelector('[data-branding-no-logo]').hidden = false;
            remove.remove();
            saved.hidden = false;
            branding.querySelector('#store-branding-file').focus();
        } catch {
            error.hidden = false;
        } finally {
            remove.disabled = false;
        }
    });
})();
