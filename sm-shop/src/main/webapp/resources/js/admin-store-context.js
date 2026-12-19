(() => {
    const { storeContext, adminPath } = document.currentScript.dataset;
    const header = "X-Admin-Store-Context";

    function isAdminUrl(value) {
        const url = new URL(value, document.baseURI);
        return url.origin === window.location.origin && url.pathname.startsWith(adminPath);
    }

    document.addEventListener("submit", event => {
        const form = event.target;
        if (form.method !== "post" || !isAdminUrl(form.action) || form.elements.namedItem("adminStoreContext")) {
            return;
        }
        const input = document.createElement("input");
        input.type = "hidden";
        input.name = "adminStoreContext";
        input.value = storeContext;
        form.append(input);
    }, true);

    window.jQuery.ajaxPrefilter((options, originalOptions, request) => {
        if (isAdminUrl(options.url)) {
            request.setRequestHeader(header, storeContext);
        }
    });

    const fetch = window.fetch.bind(window);
    window.fetch = (input, options) => {
        if (!isAdminUrl(input instanceof Request ? input.url : input)) {
            return fetch(input, options);
        }
        const headers = new Headers(options?.headers ?? (input instanceof Request ? input.headers : undefined));
        headers.set(header, storeContext);
        return fetch(input, { ...options, headers });
    };
})();
