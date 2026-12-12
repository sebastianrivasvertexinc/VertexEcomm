(() => {
    const limits = document.body.dataset;
    const numberFormat = new Intl.NumberFormat(document.documentElement.lang, { maximumFractionDigits: 2 });
    const encoder = new TextEncoder();

    function formatSize(bytes) {
        return `${numberFormat.format(bytes / (1024 * 1024))} MiB`;
    }

    document.addEventListener('submit', (event) => {
        const form = event.target;
        if (form.enctype !== 'multipart/form-data') {
            return;
        }

        form.querySelector('[data-upload-error]')?.remove();
        const fileLimit = Number(limits.uploadFileBytes);
        const imageLimit = Number(limits.imageUploadFileBytes);
        const requestLimit = Number(limits.uploadRequestBytes);
        let requestBytes = 0;
        let message;

        for (const [name, value] of new FormData(form)) {
            if (typeof value === 'string') {
                requestBytes += encoder.encode(value).length;
                continue;
            }

            const allowedSizes = [fileLimit];
            if (form.dataset.imageUpload && name === 'image') {
                allowedSizes.push(imageLimit);
            }
            const limit = Math.min(...allowedSizes.filter((size) => size > 0));
            if (value.size > limit) {
                message = `“${value.name}” exceeds the ${formatSize(limit)} file limit. Choose a smaller file and try again.`;
                break;
            }
            requestBytes += value.size;
        }

        if (!message && requestLimit > 0 && requestBytes >= requestLimit) {
            message = `This submission exceeds the ${formatSize(requestLimit)} request limit. Reduce the total size and try again.`;
        }
        if (!message) {
            return;
        }

        event.preventDefault();
        event.stopImmediatePropagation();
        const alert = document.createElement('div');
        alert.className = 'alert alert-danger';
        alert.dataset.uploadError = '';
        alert.setAttribute('role', 'alert');
        alert.tabIndex = -1;
        alert.textContent = message;
        form.prepend(alert);
        alert.focus();
    }, true);
})();
