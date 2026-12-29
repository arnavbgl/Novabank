package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ClientsTest {
  @Test
  void auditHandlesNullFields() {
    Map audit = Clients.audit(null, 42L, null, null);
    assertEquals("", audit.get("operation"));
    assertEquals(42L, audit.get("target"));
    assertEquals("", audit.get("outcome"));
    assertEquals("", audit.get("detail"));
  }

  @Test
  void auditTrimsFields() {
    Map audit = Clients.audit(" CARD_BLOCK ", 7L, " SUCCESS ", " done ");
    assertEquals("CARD_BLOCK", audit.get("operation"));
    assertEquals("SUCCESS", audit.get("outcome"));
    assertEquals("done", audit.get("detail"));
  }

  @Test
  void urlFallsBackWhenEnvValueIsBlank() {
    assertEquals("http://127.0.0.1:8081", Clients.urlValue(null, 8081));
    assertEquals("http://127.0.0.1:8081", Clients.urlValue("   ", 8081));
    assertEquals("http://127.0.0.1:8081", Clients.urlValue("/", 8081));
  }

  @Test
  void urlTrimsConfiguredValueAndTrailingSlashes() {
    assertEquals(
        "http://account-service:8082",
        Clients.urlValue(" http://account-service:8082/ ", 8081));
  }
}
