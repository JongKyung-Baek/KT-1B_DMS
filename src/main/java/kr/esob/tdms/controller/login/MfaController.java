package kr.esob.tdms.controller.login;

import java.security.MessageDigest;
import javax.servlet.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/login/mfa")
public class MfaController {
    private final MfaStore store;
    private final LoginService users;
    private final LoginSuccess success;

    public MfaController(MfaStore store, LoginService users, LoginSuccess success) {
        this.store = store;
        this.users = users;
        this.success = success;
    }

    @GetMapping
    public String challenge(HttpServletRequest req, HttpServletResponse res) {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("Referrer-Policy", "no-referrer");
        return "redirect:/login/loginPage" + (req.getParameter("retry") == null ? "" : "?mfaRetry");
    }

    @PostMapping("/cancel")
    public void cancel(HttpServletRequest req, HttpServletResponse res) throws Exception {
        HttpSession session = req.getSession(false);
        if (session != null) session.removeAttribute(MfaStart.PENDING);
        res.sendRedirect(req.getContextPath() + "/login/loginPage");
    }

    @PostMapping
    public void verify(@RequestParam(defaultValue="") String otp, HttpServletRequest req, HttpServletResponse res) throws Exception {
        HttpSession session = req.getSession(false);
        boolean hadChallenge = session != null && session.getAttribute(MfaStart.PENDING) != null;
        MfaStart.Challenge challenge = MfaStart.pending(session);
        if (challenge == null) {
            res.sendRedirect(req.getContextPath()+"/login/loginPage" + (hadChallenge ? "?mfaExpired" : ""));
            return;
        }
        UserVO user = users.getInUser(challenge.userId());
        if (user == null || !user.isEnabled() || !user.isAccountNonLocked() || user.getRoleGroup() == null
                || !challenge.userCd().equals(user.getUserCd()) || !MessageDigest.isEqual(challenge.passwordStamp(), MfaStart.stamp(user))) {
            session.removeAttribute(MfaStart.PENDING);
            res.sendRedirect(req.getContextPath()+"/login/loginPage");
            return;
        }
        if (!store.verify(challenge, otp)) {
            res.sendRedirect(req.getContextPath()+"/login/loginPage?mfaRetry");
            return;
        }
        session.removeAttribute(MfaStart.PENDING);
        req.changeSessionId();
        new HttpSessionCsrfTokenRepository().saveToken(null, req, res);
        users.setAuthority(user);
        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        try {
            success.onAuthenticationSuccess(req, res, auth);
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
            session.invalidate();
            throw e;
        }
    }
}
