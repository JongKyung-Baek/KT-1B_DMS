const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { test } = require('node:test');
const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/common_grid.js'), 'utf8');
const page = fs.readFileSync(path.join(__dirname,
    '../../main/webapp/WEB-INF/views/general/organizationmanage/insideuser/insideuserList.jsp'), 'utf8');

test('user grid opts into readable pixel widths without changing other grids', () => {
    assert.match(page, /minimumColumnWidths\s*:\s*true/);
    assert.match(source, /width: getInitialPixelGridWidth\(param\)/);
    assert.match(source, /shrinkToFit\s*:\s*param.minimumColumnWidths === true \? false : shrinkToFit/);
    const context = vm.createContext({$: {fn: {}}});
    vm.runInContext(source, context);
    context.getInvoiceContainerWidth = () => 980;
    context.totalGridWidth.userGrid = 1312;
    assert.equal(context.getInitialPixelGridWidth({gridId:'userGrid'}), null);
    assert.equal(context.getInitialPixelGridWidth({gridId:'userGrid', minimumColumnWidths:false}), null);
    const param = {gridId:'userGrid', minimumColumnWidths:true, multiSelect:true,
        layoutMode:'invoice', fillColumns:true};
    assert.equal(context.getInitialPixelGridWidth(param), 1352);
    assert.equal(context.getInvoiceGridWidth(param), 1352);
    assert.equal(context.shouldExpandInvoiceColumns(param), true);
    context.getInvoiceContainerWidth = () => 1900;
    assert.equal(context.getInitialPixelGridWidth(param), 1900);
    assert.equal(context.getInvoiceGridWidth(param), 1900);
    context.getInvoiceContainerWidth = () => 1440;
    assert.equal(context.getInvoiceGridWidth(param), 1440, 'Must shrink back after widening');
    context.getInvoiceContainerWidth = () => 980;
    assert.equal(context.getInvoiceGridWidth(param), 1352, 'Never compress below readable widths');
    context.getInvoiceContainerWidth = () => 0;
    assert.equal(context.getInitialPixelGridWidth(param), 1352);
    param.multiSelect = false;
    assert.equal(context.getInitialPixelGridWidth(param), 1312);
});
