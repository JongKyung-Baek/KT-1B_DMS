package kr.esob.tdms.controller.login;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.apache.catalina.startup.Tomcat;
import org.apache.jasper.servlet.JasperInitializer;
import org.apache.jasper.servlet.JspServlet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;
import static org.junit.jupiter.api.Assertions.*;

/** Render the actual JSPs with Jasper, without starting TDMS, its database or Docker. */
class LoginJspRenderTest {
    @TempDir Path temporary;

    @Test void loginShellAndInlinePanelsRenderWithQrAndCsrf() throws Exception {
        var tomcat = new Tomcat();
        tomcat.setBaseDir(temporary.toString());
        tomcat.setPort(0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        var context = tomcat.addContext("", Path.of("src/main/webapp").toAbsolutePath().toString());
        context.setParentClassLoader(getClass().getClassLoader());
        context.addServletContainerInitializer(new JasperInitializer(), null);
        Tomcat.addServlet(context, "jsp", new JspServlet());
        context.addServletMappingDecoded("*.jsp", "jsp");
        var application = new StaticWebApplicationContext();
        var messages = new ReloadableResourceBundleMessageSource();
        messages.setBasename(Path.of("src/main/webapp/messages/feature").toAbsolutePath().toUri().toString());
        messages.setDefaultEncoding("UTF-8");
        application.getStaticMessageSource().setParentMessageSource(messages);
        Tomcat.addServlet(context, "render", new HttpServlet() {
            @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
                String language = req.getParameter("lang");
                Locale locale = "en".equals(language) ? Locale.ENGLISH : "id".equals(language) ? new Locale("id") : Locale.KOREAN;
                req.setAttribute(DispatcherServlet.LOCALE_RESOLVER_ATTRIBUTE, new FixedLocaleResolver(locale));
                req.setAttribute("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "test-csrf-token"));
                if (!"password".equals(req.getParameter("step"))) {
                    req.getSession().setAttribute(MfaStart.PENDING, new MfaStart.Challenge("render-only", "TEST",
                            new byte[32], System.currentTimeMillis() + 300000, 0,
                            "setup".equals(req.getParameter("step")) ? new byte[20] : null));
                }
                var controller = new LoginController();
                controller.mfaLoginView = new MfaLoginView();
                var model = new ExtendedModelMap();
                try {
                    String view = controller.home(new UserVO(), req, res, model);
                    model.forEach(req::setAttribute);
                    req.getRequestDispatcher("/WEB-INF/views" + view + ".jsp").forward(req, res);
                } catch (Exception e) { throw new ServletException(e); }
            }
        });
        context.addServletMappingDecoded("/render", "render");
        try {
            tomcat.start();
            application.setServletContext(context.getServletContext());
            application.refresh();
            context.getServletContext().setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, application);
            var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            String base = "http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/render?step=";
            var password = fetch(client, base + "password", false);
            assertEquals(200, password.statusCode());
            assertTrue(password.body().contains("class=\"brand-area\""));
            assertTrue(password.body().contains("id=\"loginForm\""));
            assertFalse(password.body().contains("id=\"otpForm\""));
            var setup = fetch(client, base + "setup", true);
            assertEquals(200, setup.statusCode());
            assertTrue(setup.body().contains("data:image/png;base64,"));
            assertTrue(setup.body().contains("class=\"setup-manual\""));
            assertTrue(setup.body().contains("data-csrf-token=\"test-csrf-token\""));
            assertTrue(setup.body().contains("id=\"mfaCancelForm\""));
            assertSharedLoginControls(setup.body());
            assertFalse(setup.body().contains("<html"));
            assertFalse(setup.body().contains("<script"));
            assertFalse(setup.body().contains("id=\"loginForm\""));
            assertEquals("no-store", setup.headers().firstValue("Cache-Control").orElse(""));
            var otp = fetch(client, base + "otp", false);
            assertEquals(200, otp.statusCode());
            assertTrue(otp.body().contains("class=\"brand-area\""));
            assertTrue(otp.body().contains("id=\"otpForm\""));
            assertTrue(otp.body().contains("class=\"mfa-mode\""));
            assertFalse(otp.body().contains("class=\"setup-manual\""));
            assertSharedLoginControls(otp.body());
            for (String language : new String[] { "en", "id" }) {
                var translated = fetch(client, base + "setup&lang=" + language, false);
                assertEquals(200, translated.statusCode());
                assertTrue(translated.body().contains("data:image/png;base64,"));
                assertSharedLoginControls(translated.body());
                assertFalse(translated.body().contains("2단계 인증"));
            }
        } finally {
            application.close();
            tomcat.stop();
            tomcat.destroy();
        }
    }

    private static void assertSharedLoginControls(String html) {
        assertTrue(html.contains("class=\"login-panel mfa-panel\""));
        assertTrue(html.contains("class=\"input-group\""));
        assertTrue(html.contains("class=\"icon-box\""));
        assertTrue(html.contains("class=\"field-line\""));
        assertTrue(html.contains("class=\"login-button\""));
        assertTrue(html.contains("aria-describedby=\"otpHelp\""));
        assertFalse(html.contains("mfa-card"));
        assertFalse(html.contains("login-steps"));
        assertFalse(html.contains("otp-code"));
    }

    private static HttpResponse<String> fetch(HttpClient client, String url, boolean panel) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(45));
        if (panel) builder.header("X-TDMS-Login-Panel", "true");
        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
    }
}
