const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { test } = require('node:test');
const jsp = fs.readFileSync(path.join(__dirname,
    '../../main/webapp/WEB-INF/views/general/organizationmanage/insideuser/insideuserList.jsp'), 'utf8');
const messages = { 'feature.mfa.reset.button': 'OTP 초기화', 'feature.mfa.reset.confirm': 'Reset this account?',
    'feature.mfa.reset.done': 'Reset done', 'feature.mfa.reset.none': 'Not enrolled' };

function harness(admin = true) {
    const calls = [], prompts = [], alerts = [], notices = [];
    let confirmed = true;
    function $(arg) {
        // The reset must never read jqGrid selection or row indexes.
        assert.equal(typeof arg, 'function', 'Unexpected dependency on grid selection');
    }
    $.ajax = options => {
        const call = { options };
        calls.push(call);
        const chain = {
            done(fn) { call.success = fn; return chain; },
            fail(fn) { call.failure = fn; return chain; },
            always(fn) { call.cleanup = fn; return chain; }
        };
        return chain;
    };
    const context = vm.createContext({ $, window: {
        confirm(message) { prompts.push(message); return confirmed; }
    }, infoMessage: message => notices.push(message), alertMessage: message => alerts.push(message) });
    const script = jsp.match(/<script>([\s\S]*?)<\/script>/)[1]
        .replace(/\$\{canResetOtp \? 'true' : 'false'\}/g, String(admin))
        .replace(/<spring:escapeBody[^>]*>([\s\S]*?)<\/spring:escapeBody>/g, '$1')
        .replace(/<spring:message code='([^']+)' javaScriptEscape='true'\/>/g, (_, key) => messages[key] || key)
        .replace(/<c:url value='([^']+)'\/>/g, (_, url) => '/tdms' + url);
    vm.runInContext(script, context);
    function button(userCd, userId) {
        return { disabled: false, getAttribute(name) {
            return name === 'data-user-cd' ? userCd : userId;
        } };
    }
    function event() {
        return { prevented: false, stopped: false,
            preventDefault() { this.prevented = true; }, stopPropagation() { this.stopped = true; } };
    }
    return { context, calls, prompts, alerts, notices, button, event,
        set confirmed(value) { confirmed = value; } };
}

test('each row formats its own escaped target, with no global reset button', () => {
    const h = harness();
    const html = h.context.formatUserOtpReset(null, {}, { userCd: 'U2', userId: 'second.user' });
    assert.match(html, /data-user-cd="U2"/);
    assert.match(html, /data-user-id="second.user"/);
    assert.match(html, /aria-label="second.user · OTP 초기화"/);
    assert.match(html, /onclick="return resetOtp\(this, event\)"/);
    assert.doesNotMatch(jsp.slice(jsp.indexOf('<body>')), /<button/);
    const escaped = h.context.formatUserOtpReset(null, {}, { userCd: 'a"<b>', userId: "x'&<>" });
    assert.match(escaped, /data-user-cd="a&quot;&lt;b&gt;"/);
    assert.match(escaped, /data-user-id="x&#39;&amp;&lt;&gt;"/);
    assert.equal(h.context.formatUserOtpReset(null, {}, {}), '');
    assert.equal(harness(false).context.formatUserOtpReset(null, {}, { userCd: 'U2' }), '');
});

test('clicked account alone is posted, independent of selected rows, and does not select the row', () => {
    const h = harness(), button = h.button('U2', 'second.user'), event = h.event();
    assert.equal(h.context.resetOtp(button, event), false);
    assert.equal(event.prevented, true);
    assert.equal(event.stopped, true);
    assert.equal(h.prompts[0], 'second.user\nReset this account?');
    assert.equal(h.calls.length, 1);
    const request = h.calls[0].options;
    assert.equal(request.url, '/tdms/general/organizationmanage/insideuser/resetOtp');
    assert.equal(request.type, 'POST');
    assert.equal(JSON.stringify(request.data), '{"userCd":"U2"}');
    assert.equal(button.disabled, true);
    h.context.resetOtp(button, h.event());
    assert.equal(h.calls.length, 1, 'Duplicate reset must be blocked');
    h.calls[0].success({ success: true });
    h.calls[0].cleanup();
    assert.equal(button.disabled, false);
    assert.deepEqual(h.notices, ['Reset done']);
});

test('cancel, missing account and non-admin attempts never post', () => {
    const h = harness();
    h.confirmed = false;
    h.context.resetOtp(h.button('U2', 'second.user'), h.event());
    h.confirmed = true;
    h.context.resetOtp(h.button(' ', ''), h.event());
    h.context.resetOtp(null, h.event());
    assert.equal(h.calls.length, 0);
    const unprivileged = harness(false);
    unprivileged.context.resetOtp(unprivileged.button('U2', 'second.user'), unprivileged.event());
    assert.equal(unprivileged.calls.length, 0);
});

test('missing enrollment and failed requests restore the clicked button', () => {
    for (const failure of [false, true]) {
        const h = harness(), button = h.button('U2', 'second.user');
        h.context.resetOtp(button, h.event());
        if (failure) h.calls[0].failure();
        else h.calls[0].success({ success: false });
        h.calls[0].cleanup();
        assert.equal(button.disabled, false);
        assert.equal(h.alerts.length, 1);
        assert.equal(h.notices.length, 0);
        assert.equal(h.calls.length, 1);
    }
});
