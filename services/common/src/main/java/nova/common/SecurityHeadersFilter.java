package nova.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {
  @Override
  protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("X-Frame-Options", "DENY");
    res.setHeader("Referrer-Policy", "no-referrer");
    // Camera stays available to this origin for the KYC live-selfie capture;
    // microphone, geolocation and payment are never needed by the banking UI.
    res.setHeader(
        "Permissions-Policy", "camera=(self), microphone=(), geolocation=(), payment=()");
    // 'unsafe-eval' is required: the Angular frontend is bundled with esbuild and
    // uses the Angular JIT compiler (@angular/compiler in ui/main.ts), which
    // compiles component templates at runtime via new Function/eval. Without it
    // bootstrap throws an EvalError and the page stays blank (white screen).
    // blob: in img-src/media-src allows local previews of the KYC photograph,
    // signature and live-selfie captures before upload.
    res.setHeader(
        "Content-Security-Policy",
        "default-src 'self'; script-src 'self' 'unsafe-eval'; style-src 'self' 'unsafe-inline';"
            + " img-src 'self' data: blob:; media-src 'self' blob:; connect-src 'self';"
            + " frame-ancestors 'none'");
    String uri = req.getRequestURI();
    if (uri != null && (uri.startsWith("/api/") || uri.startsWith("/internal/"))) {
      res.setHeader("Cache-Control", "no-store");
    }
    chain.doFilter(req, res);
  }
}
