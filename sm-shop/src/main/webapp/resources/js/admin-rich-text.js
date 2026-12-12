(() => {
    const Jodit = window.Jodit;
    if (!Jodit) {
        return;
    }

    const imageLibrary = document.currentScript.dataset.imageLibrary;
    let imagePicker;
    window.addEventListener('message', event => {
        if (!imagePicker || event.origin !== window.location.origin || event.source !== imagePicker.popup
                || event.data?.type !== 'admin-rich-text-image' || typeof event.data.url !== 'string') {
            return;
        }

        const url = new URL(event.data.url, window.location.href);
        if (url.protocol === 'http:' || url.protocol === 'https:') {
            imagePicker.editor.s.restore();
            imagePicker.editor.s.insertImage(event.data.url);
        }
        imagePicker = undefined;
    });

    document.querySelectorAll('textarea[data-rich-text]').forEach(textarea => {
        const editor = Jodit.make(textarea, {
            buttons: [
                'undo', 'redo', '|', 'paragraph', 'font', 'fontsize', '|', 'bold', 'italic',
                'underline', 'strikethrough', 'subscript', 'superscript', 'brush', '|', 'ul', 'ol', 'indent', 'outdent',
                'align', '|', 'link', 'image', 'imageLibrary', 'table', 'hr', 'symbols', '|',
                'eraser', 'find', 'source', 'fullsize'
            ],
            controls: {
                imageLibrary: {
                    icon: 'folder',
                    tooltip: 'Browse image library',
                    mode: Jodit.MODE_WYSIWYG,
                    exec(editor) {
                        editor.s.save();
                        const popup = window.open(imageLibrary, 'adminRichTextImageLibrary',
                            'popup,width=820,height=740');
                        if (popup) {
                            imagePicker = { editor, popup };
                            popup.focus();
                        } else {
                            editor.s.restore();
                        }
                    }
                }
            },
            toolbarAdaptive: false,
            toolbarButtonSize: 'middle',
            minHeight: 240,
            showCharsCounter: false,
            showWordsCounter: true,
            showXPathInStatusbar: false,
            hidePoweredByJodit: true,
            sourceEditor: 'area',
            beautifyHTML: false
        });

        editor.container.classList.add('admin-rich-text-editor');
        const label = textarea.labels[0];
        if (label) {
            label.id ||= textarea.id + '-label';
            editor.editor.setAttribute('aria-labelledby', label.id);
        }
        textarea.form.addEventListener('submit', () => {
            if (editor.getMode() === Jodit.MODE_SOURCE) {
                editor.setMode(Jodit.MODE_WYSIWYG);
            }
            editor.synchronizeValues();
        });
    });
})();
