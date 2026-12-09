const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const { test } = require('node:test');
const path = require('node:path');
const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/login-mfa.js'), 'utf8');

function harness(step = 'password') {
    const submits = {}, windowEvents = {}, calls = [], metas = {}, modes = [];
    let reloads = 0, current, next;
    function stage(kind, token, qr = false) {
        const nodes = {
            '#loginPending': { hidden: true }, '#loginRequestError': { hidden: true, textContent: '' },
            '#loginRecovery': { hidden: true },
            '#userId': { focus() { result.focus = 'userId'; } },
            '#otp': { focus() { result.focus = 'otp'; } },
            '#mfaTitle': { focus() { result.focus = 'mfaTitle'; } }
        };
        const buttons = [{ disabled: false }, { disabled: false }];
        const result = {
            dataset: { step: kind, csrfToken: token, csrfHeader: 'X-CSRF-TOKEN', csrfParameter: '_csrf',
                loginUrl: '/tdms/login/loginPage', requestError: 'Refresh to continue' },
            buttons, nodes, attrs: {}, focus: null,
            querySelector(selector) { return selector === '.setup-manual' ? (qr ? {} : null) : nodes[selector]; },
            querySelectorAll() { return buttons; },
            setAttribute(key, value) { result.attrs[key] = value; },
            replaceWith(replacement) { current = replacement; }
        };
        return result;
    }
    current = stage(step, 'old-token');
    next = stage('otp', 'rotated-token', true);
    const document = {
        body: { classList: { toggle(name, value) { modes.push([name, value]); } } },
        getElementById(id) { return id === 'loginStage' ? current : null; },
        querySelector(selector) { return { setAttribute(key, value) { metas[selector] = value; } }; },
        importNode(node) { return node; },
        addEventListener(type, fn) { submits[type] = fn; }
    };
    let respond = async () => ({ ok: true, url: 'https://example.test/tdms/login/loginPage', text: async () => 'panel' });
    const window = {
        fetch(...args) { calls.push(args); return respond(...args); },
        DOMParser: class { parseFromString() { return { getElementById() { return next; } }; } },
        location: { href: 'https://example.test/tdms/login/loginPage', reload() { reloads++; } },
        addEventListener(type, fn) { windowEvents[type] = fn; }
    };
    vm.runInNewContext(source, { window, document, URL, URLSearchParams,
        FormData: class { constructor(form) { return new Map(Object.entries(form.fields)); } } });
    function form(id = 'loginForm') {
        const password = { value: 'not-logged-password' };
        return { id, action: 'https://example.test/tdms/login/' + (id === 'loginForm' ? 'loginProcess' : 'mfa/cancel'),
            fields: { userId: 'alice', userPw: password.value, _csrf: current.dataset.csrfToken },
            password, querySelector() { return id === 'loginForm' ? password : null; } };
    }
    function submit(form) {
        const event = { target: form, prevented: false, preventDefault() { this.prevented = true; } };
        return { event, promise: submits.submit(event) };
    }
    return { stage, form, submit, calls, metas, modes, windowEvents, window,
        get current() { return current; }, get next() { return next; }, set next(value) { next = value; },
        set respond(fn) { respond = fn; }, get reloads() { return reloads; } };
}

test('password succeeds in place, rotates CSRF metadata and focuses enrollment heading', async () => {
    const h = harness(), original = h.current, form = h.form();
    const { event, promise } = h.submit(form);
    assert.equal(event.prevented, true);
    assert.equal(form.password.value, '');
    assert.equal(original.buttons[0].disabled, true);
    await promise;
    assert.equal(h.calls.length, 1);
    assert.equal(h.calls[0][1].headers['X-TDMS-Login-Panel'], 'true');
    assert.equal(h.calls[0][1].body.get('_csrf'), 'old-token');
    assert.equal(h.current, h.next);
    assert.equal(h.metas['meta[name="_csrf"]'], 'rotated-token');
    assert.equal(h.current.focus, 'mfaTitle');
    assert.equal(h.current.attrs['aria-busy'], 'false');
    assert.equal(h.current.buttons[0].disabled, false);
    assert.equal(h.current.nodes['#loginPending'].hidden, true);
});

test('blocks duplicate password posts while in flight', async () => {
    const h = harness();
    let resolve;
    h.respond = () => new Promise(done => { resolve = done; });
    const first = h.submit(h.form());
    const second = h.submit(h.form());
    await second.promise;
    assert.equal(second.event.prevented, true);
    assert.equal(h.calls.length, 1);
    resolve({ ok: true, url: 'https://example.test/tdms/login/loginPage', text: async () => 'panel' });
    await first.promise;
    assert.equal(h.current.buttons[0].disabled, false);
});

test('failed credentials remain in password stage without navigation or another POST', async () => {
    const h = harness();
    h.next = h.stage('password', 'same-session-token');
    await h.submit(h.form()).promise;
    assert.equal(h.current.dataset.step, 'password');
    assert.equal(h.current.focus, 'userId');
    assert.equal(h.current.nodes['#userId'].value, 'alice');
    assert.equal(h.calls.length, 1);
});

test('cancel replaces OTP with password panel and updates current token', async () => {
    const h = harness('otp');
    h.next = h.stage('password', 'cancel-token');
    await h.submit(h.form('mfaCancelForm')).promise;
    assert.match(h.calls[0][0], /mfa\/cancel$/);
    assert.equal(h.current.dataset.step, 'password');
    assert.equal(h.metas['meta[name="_csrf"]'], 'cancel-token');
});

test('registered users focus code, and final OTP submits natively with double-submit guard', async () => {
    const h = harness();
    h.next = h.stage('otp', 'rotated-token');
    await h.submit(h.form()).promise;
    assert.equal(h.current.focus, 'otp');
    const first = h.submit(h.form('otpForm'));
    await first.promise;
    assert.equal(first.event.prevented, false);
    const duplicate = h.submit(h.form('otpForm'));
    await duplicate.promise;
    assert.equal(duplicate.event.prevented, true);
    assert.equal(h.calls.length, 1);
});

test('network, 403, server and unexpected response errors clean UI without retrying credentials', async () => {
    for (const failure of [
        async () => { throw new Error('offline'); },
        async () => ({ ok: false, status: 403 }),
        async () => ({ ok: false, status: 500 }),
        async () => ({ ok: true, url: 'https://evil.test/login', text: async () => 'bad' }),
        async () => ({ ok: true, url: 'https://example.test/error', text: async () => 'error' })
    ]) {
        const h = harness(), original = h.current;
        h.respond = failure;
        await h.submit(h.form()).promise;
        assert.equal(h.current, original);
        assert.equal(h.calls.length, 1);
        assert.equal(h.current.buttons[0].disabled, false);
        assert.equal(h.current.nodes['#loginRequestError'].textContent, 'Refresh to continue');
        assert.equal(h.current.nodes['#loginRequestError'].hidden, false);
        assert.equal(h.current.nodes['#loginRecovery'].hidden, false);
        assert.equal(h.current.nodes['#loginPending'].hidden, true);
    }
});

test('back-forward cache restores authoritative server state', () => {
    const h = harness();
    h.windowEvents.pageshow({ persisted: false });
    assert.equal(h.reloads, 0);
    h.windowEvents.pageshow({ persisted: true });
    assert.equal(h.reloads, 1);
});
