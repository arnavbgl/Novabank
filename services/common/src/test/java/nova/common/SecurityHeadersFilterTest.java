package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SecurityHeadersFilterTest {
  private final SecurityHeadersFilter filter = new SecurityHeadersFilter();

  private MockHttpServletResponse run(String uri) throws Exception {
    var req = new MockHttpServletRequest();
    req.setRequestURI(uri);
    var res = new MockHttpServletResponse();
    var chained = new AtomicBoolean(false);
    filter.doFilterInternal(req, res, (request, response) -> chained.set(true));
    assertTrue(chained.get(), "filter chain must continue");
    return res;
  }

  @Test
  void setsSecurityHeadersAndRestrictsPermissions() throws Exception {
    var res = run("/api/state");
    assertEquals("nosniff", res.getHeader("X-Content-Type-Options"));
    assertEquals("DENY", res.getHeader("X-Frame-Options"));
    assertEquals("no-referrer", res.getHeader("Referrer-Policy"));
    String policy = res.getHeader("Permissions-Policy");
    assertNotNull(policy);
    assertTrue(policy.contains("camera=(self)"));
    assertTrue(policy.contains("microphone=()"));
    assertTrue(policy.contains("geolocation=()"));
    assertTrue(policy.contains("payment=()"));
    assertTrue(res.getHeader("Content-Security-Policy").contains("frame-ancestors 'none'"));
  }

  @Test
  void apiAndInternalResponsesAreNotCached() throws Exception {
    assertEquals("no-store", run("/api/state").getHeader("Cache-Control"));
    assertEquals("no-store", run("/internal/kyc").getHeader("Cache-Control"));
    assertNull(run("/index.html").getHeader("Cache-Control"));
  }
}
