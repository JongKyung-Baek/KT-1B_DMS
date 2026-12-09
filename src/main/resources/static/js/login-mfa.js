(function (window, document) {
    'use strict';
    var busy = false;

    function syncStage(stage, focus) {
        var otp = stage.dataset.step === 'otp';
        document.body.classList.toggle('mfa-mode', otp);
        // Password authentication rotates the session. The shared CSRF helper reads these metas.
        ['token', 'header', 'parameter'].forEach(function (part) {
            var metaName = part === 'token' ? '_csrf' : '_csrf_' + part;
            var meta = document.querySelector('meta[name="' + metaName + '"]');
            if (meta) meta.setAttribute('content', stage.dataset['csrf' + part.charAt(0).toUpperCase() + part.slice(1)]);
        });
        if (focus) {
            var target = stage.querySelector(otp ? (stage.querySelector('.setup-manual') ? '#mfaTitle' : '#otp') : '#userId');
            if (target) target.focus();
        }
    }

    function setBusy(stage, value) {
        busy = value;
        stage.setAttribute('aria-busy', String(value));
        stage.querySelectorAll('button').forEach(function (button) { button.disabled = value; });
        var pending = stage.querySelector('#loginPending');
        if (pending) pending.hidden = !value;
    }

    document.addEventListener('submit', async function (event) {
        var form = event.target;
        if (!form || !['loginForm', 'mfaCancelForm', 'otpForm'].includes(form.id)) return;
        var stage = document.getElementById('loginStage');
        if (!stage) return;
        if (busy) { event.preventDefault(); return; }
        // Keep final OTP authentication and its existing success/password-change redirects native.
        if (form.id === 'otpForm' || !window.fetch || !window.DOMParser) {
            setBusy(stage, true);
            return;
        }
        event.preventDefault();
        var payload = new URLSearchParams(new FormData(form));
        var password = form.querySelector('input[type="password"]');
        if (password) password.value = '';
        setBusy(stage, true);
        stage.querySelector('#loginRequestError').hidden = true;
        stage.querySelector('#loginRecovery').hidden = true;
        try {
            var response = await window.fetch(form.action, {
                method: 'POST', body: payload, credentials: 'same-origin', cache: 'no-store',
                headers: { 'X-TDMS-Login-Panel': 'true' }
            });
            if (!response.ok) throw new Error('Login request failed');
            var expected = new URL(stage.dataset.loginUrl, window.location.href);
            var actual = new URL(response.url, window.location.href);
            if (actual.origin !== expected.origin || actual.pathname !== expected.pathname) {
                throw new Error('Unexpected login response');
            }
            var html = new window.DOMParser().parseFromString(await response.text(), 'text/html');
            var next = html.getElementById('loginStage');
            if (!next || !['password', 'otp'].includes(next.dataset.step) || !next.dataset.csrfToken) {
                throw new Error('Invalid login panel');
            }
            var mounted = document.importNode(next, true);
            stage.replaceWith(mounted);
            stage = mounted;
            if (form.id === 'loginForm' && stage.dataset.step === 'password') {
                stage.querySelector('#userId').value = payload.get('userId') || '';
            }
            syncStage(stage, true);
        } catch (error) {
            // Never retry a password POST automatically; it could lock the account.
            // A fresh GET can recover a challenge even if its POST response was lost.
            var message = stage.querySelector('#loginRequestError');
            message.textContent = stage.dataset.requestError;
            message.hidden = false;
            stage.querySelector('#loginRecovery').hidden = false;
        } finally {
            setBusy(stage, false);
        }
    });

    window.addEventListener('pageshow', function (event) {
        if (event.persisted) window.location.reload();
    });
    var initial = document.getElementById('loginStage');
    if (initial) syncStage(initial, false);
})(window, document);
