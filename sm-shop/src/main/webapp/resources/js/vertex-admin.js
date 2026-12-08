isc.SectionStack.addProperties({ sectionHeaderClass: "SectionHeader", headerHeight: 32 });
isc.SectionItem.addProperties({ sectionHeaderClass: "SectionHeader", height: 32 });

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
