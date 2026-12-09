package kr.esob.tdms.controller.login;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoginInlineMfaTest {
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @Test void passwordSuccessRotatesSessionButReturnsToSameLoginPageWithoutAuthentication() throws Exception {
        var handler = new MfaStart();
        handler.store = mock(MfaStore.class);
        handler.login = mock(LoginSuccess.class);
        var user = new UserVO();
        user.setUserId("alice"); user.setUserCd("U1"); user.setUserPwd("hash");
        var request = new MockHttpServletRequest();
        request.setContextPath("/tdms");
        var old = request.getSession();
        old.setAttribute("untrusted", "old session value");
        when(handler.login.resolveLoginLanguage(request, old)).thenReturn("id");
        when(handler.store.enrollment("U1")).thenReturn(new MfaStore.Enrollment(3, new byte[20]));
        var response = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(request, response,
                new UsernamePasswordAuthenticationToken(user, null, java.util.List.of()));
        assertEquals("/tdms/login/loginPage", response.getRedirectedUrl());
        assertNotSame(old, request.getSession());
        assertNull(request.getSession().getAttribute("untrusted"));
        assertEquals(new Locale("id", "ID"), request.getSession().getAttribute(SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME));
        assertEquals(3, MfaStart.pending(request.getSession()).generation());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(handler.login, never()).onAuthenticationSuccess(any(), any(), any());
    }

    @Test void loginPageAndAjaxPanelUseSessionProofNotClientSuppliedFlags() throws Exception {
        var controller = new LoginController();
        controller.mfaLoginView = new MfaLoginView();
        var request = new MockHttpServletRequest();
        request.setParameter("mfaRequired", "true");
        var model = new ExtendedModelMap();
        assertEquals("/login/login", controller.home(new UserVO(), request, new MockHttpServletResponse(), model));
        assertEquals(false, model.get("mfaRequired"));
        request.addHeader("X-TDMS-Login-Panel", "true");
        request.getSession().setAttribute(MfaStart.PENDING, pending());
        var response = new MockHttpServletResponse();
        assertEquals("/login/loginPanel", controller.home(new UserVO(), request, response, model));
        assertEquals(true, model.get("mfaRequired"));
        assertEquals("no-store", response.getHeader("Cache-Control"));
        assertTrue(response.getHeaders("Vary").contains("X-TDMS-Login-Panel"));
    }

    @Test void passwordFailureMessageIsConsumedInTheInlinePanel() throws Exception {
        var controller = new LoginController();
        controller.mfaLoginView = new MfaLoginView();
        var request = new MockHttpServletRequest();
        request.getSession().setAttribute(LoginFailure.LOGIN_ERROR_SESSION_KEY, "Invalid login");
        controller.home(new UserVO(), request, new MockHttpServletResponse(), new ExtendedModelMap());
        assertEquals("Invalid login", request.getAttribute("errorMsg"));
        assertNull(request.getSession().getAttribute(LoginFailure.LOGIN_ERROR_SESSION_KEY));
    }

    @Test void cancelClearsPendingChallengeAndPreventsOtpCompletion() throws Exception {
        var store = mock(MfaStore.class);
        var users = mock(LoginService.class);
        var success = mock(LoginSuccess.class);
        var controller = new MfaController(store, users, success);
        var request = new MockHttpServletRequest();
        request.setContextPath("/tdms");
        request.getSession().setAttribute(MfaStart.PENDING, pending());
        var response = new MockHttpServletResponse();
        controller.cancel(request, response);
        assertEquals("/tdms/login/loginPage", response.getRedirectedUrl());
        assertNull(MfaStart.pending(request.getSession()));
        response = new MockHttpServletResponse();
        controller.verify("123456", request, response);
        assertEquals("/tdms/login/loginPage", response.getRedirectedUrl());
        verifyNoInteractions(store, users, success);
    }

    @Test void expiredOtpPostReturnsToPasswordStepWithAnExplanation() throws Exception {
        var store = mock(MfaStore.class);
        var users = mock(LoginService.class);
        var success = mock(LoginSuccess.class);
        var controller = new MfaController(store, users, success);
        var request = new MockHttpServletRequest();
        request.getSession().setAttribute(MfaStart.PENDING,
                new MfaStart.Challenge("alice", "U1", new byte[32], 0, 0, null));
        var response = new MockHttpServletResponse();
        controller.verify("123456", request, response);
        assertEquals("/login/loginPage?mfaExpired", response.getRedirectedUrl());
        assertNull(MfaStart.pending(request.getSession()));
        request.setParameter("mfaExpired", "");
        var model = new ExtendedModelMap();
        new MfaLoginView().prepare(request, response, model);
        assertEquals(false, model.get("mfaRequired"));
        assertEquals(true, model.get("mfaExpired"));
        verifyNoInteractions(store, users, success);
    }

    @Test void legacyMfaPageRedirectsToUnifiedLoginIncludingRetry() {
        var controller = new MfaController(mock(MfaStore.class), mock(LoginService.class), mock(LoginSuccess.class));
        var request = new MockHttpServletRequest();
        assertEquals("redirect:/login/loginPage", controller.challenge(request, new MockHttpServletResponse()));
        request.setParameter("retry", "");
        assertEquals("redirect:/login/loginPage?mfaRetry", controller.challenge(request, new MockHttpServletResponse()));
    }

    private static MfaStart.Challenge pending() {
        return new MfaStart.Challenge("alice", "U1", new byte[32], System.currentTimeMillis() + 300000, 0, null);
    }
}
