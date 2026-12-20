isc.SectionStack.addProperties({ sectionHeaderClass: "SectionHeader", headerHeight: 32 });
isc.SectionItem.addProperties({ sectionHeaderClass: "SectionHeader", height: 32 });

// Use the widget's sizing API so its virtual rows and editor hit areas stay aligned.
isc.defineClass("AdminListGrid", "ListGrid").addProperties({
    border: 0,
    headerHeight: 42,
    cellHeight: 42,
    filterEditorHeight: 40,
    alternateRecordStyles: false
});

isc.defineClass("AdminCategoryTree", "TreeGrid").addProperties({
    styleName: "admin-category-tree",
    border: 0,
    cellHeight: 40,
    indentSize: 16,
    iconSize: 18,
    openerIconSize: 24,
    extraIconGap: 6,
    animateFolders: false,

    initWidget: function () {
        this.Super("initWidget", arguments);
        var root = this.data.find("categoryId", "-1");
        if (root) {
            this.data.openFolder(root);
        }
    },

    getBaseStyle: function (record) {
        return record && record.categoryId === "-1" ? "adminCategoryRoot" : "adminCategoryNode";
    }
});

/* Keep SmartClient widgets sized to their container, including after a viewport change. */
function mountAdminGrid(grid, minimumWidth) {
    var container = document.getElementById('admin-grid');
    grid.setHtmlElement(container);

    function resizeGrid() {
        grid.setWidth(Math.max(container.clientWidth, minimumWidth || 0));
    }

    isc.Page.setEvent('load', function () {
        resizeGrid();
        grid.draw();
        if (window.ResizeObserver) {
            new ResizeObserver(resizeGrid).observe(container);
        } else {
            window.addEventListener('resize', resizeGrid);
        }
    });
}

// Keep the tab row in view when moving between tax pages after scrolling.
document.addEventListener('click', function (event) {
    const link = event.target.closest('.tax-section-tabs a[aria-current]');
    if (!link || event.defaultPrevented || event.button !== 0 ||
            event.ctrlKey || event.metaKey || event.shiftKey || event.altKey ||
            link.closest('.tax-section-tabs').getBoundingClientRect().top > 1) {
        return;
    }

    const destination = new URL(link.href);
    destination.hash = 'admin-section-tabs';
    event.preventDefault();
    window.location.assign(destination);
});
