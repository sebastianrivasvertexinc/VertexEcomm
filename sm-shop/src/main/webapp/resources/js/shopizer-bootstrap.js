(function () {
    'use strict';

    // Theme selectors use the open state on the dropdown wrapper.
    document.addEventListener('shown.bs.dropdown', function (event) {
        event.target.parentElement.classList.add('open');
    });
    document.addEventListener('hidden.bs.dropdown', function (event) {
        event.target.parentElement.classList.remove('open');
    });
}());
