<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@page import="kr.esob.tdms.commonlogic.message.LocaleUtil"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="spring" uri="http://www.springframework.org/tags" %>
<div id="loginStage" class="login-stage" data-step="${mfaRequired ? 'otp' : 'password'}"
     data-csrf-token="${_csrf.token}" data-csrf-header="${_csrf.headerName}" data-csrf-parameter="${_csrf.parameterName}"
     data-login-url="<c:url value='/login/loginPage'/>"
     data-request-error="<spring:message code='feature.mfa.inline.requestError' htmlEscape='true'/>">
  <p id="loginRequestError" class="login-step-error" role="alert" hidden></p>
  <a id="loginRecovery" class="login-recovery" href="<c:url value='/login/loginPage'/>" hidden><spring:message code="feature.mfa.inline.reload"/></a>
  <p id="loginPending" class="login-step-status" role="status" hidden><spring:message code="feature.mfa.inline.pending"/></p>
  <c:if test="${not empty errorMsg}"><p class="login-step-error" role="alert"><c:out value="${errorMsg}"/></p></c:if>
  <c:if test="${mfaExpired}"><p class="login-step-error" role="alert"><spring:message code="feature.mfa.inline.expired"/></p></c:if>
  <c:choose>
    <c:when test="${mfaRequired}">
      <section class="login-panel mfa-panel" aria-labelledby="mfaTitle">
        <h1 id="mfaTitle" tabindex="-1"><spring:message code="feature.mfa.title"/></h1>
        <p class="otp-user-info"><c:out value="${account}"/> · <spring:message code="feature.mfa.inline.passwordVerified"/></p>
        <c:choose>
          <c:when test="${not empty setupKey}">
            <c:if test="${not empty setupQr}">
              <div class="setup-qr">
                <p class="mfa-help"><spring:message code="feature.mfa.setup.qr.help"/></p>
                <spring:message code="feature.mfa.setup.qr.alt" var="qrAlt"/>
                <img src="<c:out value='${setupQr}'/>" alt="<c:out value='${qrAlt}'/>" width="280" height="280">
              </div>
            </c:if>
            <c:if test="${setupQrUnavailable}"><p class="mfa-help" role="status"><spring:message code="feature.mfa.setup.qr.unavailable"/></p></c:if>
            <details class="setup-manual" ${empty setupQr ? 'open' : ''}>
              <summary><spring:message code="feature.mfa.setup.manual"/></summary>
              <p class="mfa-help"><spring:message code="feature.mfa.setup"/></p>
              <p>TDMS · <c:out value="${account}"/><code><c:out value="${setupKey}"/></code></p>
            </details>
          </c:when>
        </c:choose>
        <p id="otpHelp" class="mfa-help"><spring:message code="feature.mfa.inline.codeHelp"/></p>
        <c:if test="${param.mfaRetry != null}"><p class="login-step-error" role="alert"><spring:message code="feature.mfa.retry"/></p></c:if>
        <form id="otpForm" method="post" action="<c:url value='/login/mfa'/>">
          <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
          <div class="input-group">
            <span class="icon-box" aria-hidden="true">
              <svg class="field-icon" viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                <path d="M12 3 4 6v5c0 5 4 8 8 10 4-2 8-5 8-10V6l-8-3Z"/>
                <path d="m8.5 12 2.3 2.3 4.7-4.8"/>
              </svg>
            </span>
            <span class="field-line" aria-hidden="true"></span>
            <input id="otp" name="otp" type="text" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" autocomplete="one-time-code" placeholder="<spring:message code='feature.mfa.code'/>" aria-label="<spring:message code='feature.mfa.code'/>" aria-describedby="otpHelp" required ${empty setupKey ? 'autofocus' : ''}>
          </div>
          <button class="login-button" type="submit"><spring:message code="feature.mfa.verify"/></button>
        </form>
        <form id="mfaCancelForm" method="post" action="<c:url value='/login/mfa/cancel'/>">
          <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}">
          <button class="secondary-button" type="submit"><spring:message code="feature.mfa.inline.changeAccount"/></button>
        </form>
      </section>
    </c:when>
    <c:otherwise>
      <form id="loginForm" name="loginForm" class="login-panel" action="${pageContext.request.contextPath}/login/loginProcess" method="POST">
        <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}" />
        <input type="hidden" id="loginLanguage" name="lang" value="<%=LocaleUtil.getCurrentLanguage(request) %>" />
        <div class="input-group">
          <span class="icon-box">
            <svg class="field-icon" viewBox="0 0 32 32" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
              <path fill="#FFFFFF" d="M16 16.2c4.15 0 7.5-3.35 7.5-7.5S20.15 1.2 16 1.2 8.5 4.55 8.5 8.7s3.35 7.5 7.5 7.5Z"/>
              <path fill="#FFFFFF" d="M3.8 30.2c.55-7.2 5.4-11.4 12.2-11.4s11.65 4.2 12.2 11.4c.05.55-.4 1-1 1H4.8c-.6 0-1.05-.45-1-1Z"/>
            </svg>
          </span>
          <span class="field-line"></span>
          <input type="text" id="userId" name="userId" placeholder="<spring:message code='feature.login.username'/>" aria-label="<spring:message code='feature.login.username'/>" autocomplete="username" required autofocus />
        </div>
        <div class="input-group">
          <span class="icon-box">
            <svg class="field-icon" viewBox="0 0 32 32" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
              <path fill="#FFFFFF" d="M23.3 12.6h-1.35V8.9C21.95 5.05 19.25 2.1 16 2.1S10.05 5.05 10.05 8.9v3.7H8.7c-2.05 0-3.7 1.65-3.7 3.7v9.85c0 2.05 1.65 3.7 3.7 3.7h14.6c2.05 0 3.7-1.65 3.7-3.7V16.3c0-2.05-1.65-3.7-3.7-3.7Zm-9.75-3.7c0-1.95 1.1-3.35 2.45-3.35s2.45 1.4 2.45 3.35v3.7h-4.9V8.9Zm3.95 12.25v3.2c0 .85-.65 1.5-1.5 1.5s-1.5-.65-1.5-1.5v-3.2c-.8-.5-1.3-1.35-1.3-2.35 0-1.55 1.25-2.8 2.8-2.8s2.8 1.25 2.8 2.8c0 1-.5 1.85-1.3 2.35Z"/>
            </svg>
          </span>
          <span class="field-line"></span>
          <input type="password" id="userPw" name="userPw" placeholder="<spring:message code='feature.login.password'/>" aria-label="<spring:message code='feature.login.password'/>" autocomplete="current-password" required />
        </div>
        <div class="option-row">
          <label class="remember"><input type="checkbox" id="rememberId" name="rememberId" checked /><span><spring:message code="feature.login.remember"/></span></label>
        </div>
        <button class="login-button" type="submit"><spring:message code="feature.login.submit"/></button>
      </form>
    </c:otherwise>
  </c:choose>
</div>
