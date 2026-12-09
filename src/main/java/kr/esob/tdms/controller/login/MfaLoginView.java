package kr.esob.tdms.controller.login;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.apache.commons.codec.binary.Base32;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

/** Populates only the current session's pending login step; never authenticates it. */
@Component
public class MfaLoginView {
    public void prepare(HttpServletRequest req, HttpServletResponse res, Model model) {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("Pragma", "no-cache");
        res.setHeader("Referrer-Policy", "no-referrer");
        res.addHeader("Vary", "X-TDMS-Login-Panel");
        var session = req.getSession(false);
        boolean hadChallenge = session != null && session.getAttribute(MfaStart.PENDING) != null;
        var challenge = MfaStart.pending(session);
        model.addAttribute("mfaRequired", challenge != null);
        model.addAttribute("mfaExpired", challenge == null && (hadChallenge || req.getParameter("mfaExpired") != null));
        if (challenge == null) return;
        model.addAttribute("account", challenge.userId());
        if (challenge.enrollment() != null) {
            String setupKey = new Base32().encodeToString(challenge.enrollment());
            model.addAttribute("setupKey", setupKey);
            try {
                model.addAttribute("setupQr", MfaSetupQr.pngDataUrl(challenge.userId(), setupKey));
            } catch (IllegalStateException e) {
                model.addAttribute("setupQrUnavailable", true);
            }
        }
    }
}
