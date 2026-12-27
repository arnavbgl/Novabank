package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class InternalTest {
  private MockHttpServletRequest request(String actorId, String role) {
    var req = new MockHttpServletRequest();
    req.addHeader("X-Internal-Key", Internal.key());
    if (actorId != null) req.addHeader("X-Actor-Id", actorId);
    if (role != null) req.addHeader("X-Actor-Role", role);
    return req;
  }

  @Test
  void validActorHeadersAreParsedAndTrimmed() {
    var req = request(" 42 ", " CUSTOMER ");
    req.addHeader("X-Actor-Name", " Arnav Baghel ");
    req.addHeader("X-Actor-Email", " arnav@example.com ");
    Dtos.Person actor = Internal.actor(req);
    assertEquals(42L, actor.id());
    assertEquals("CUSTOMER", actor.role());
    assertEquals("Arnav Baghel", actor.name());
    assertEquals("arnav@example.com", actor.email());
  }

  @Test
  void malformedActorIdIsUnauthorizedNotServerError() {
    ApiException e =
        assertThrows(ApiException.class, () -> Internal.actor(request("not-a-number", "CUSTOMER")));
    assertEquals(HttpStatus.UNAUTHORIZED, e.status());
  }

  @Test
  void blankOrNonPositiveActorIsUnauthorized() {
    assertEquals(
        HttpStatus.UNAUTHORIZED,
        assertThrows(ApiException.class, () -> Internal.actor(request(" ", "CUSTOMER"))).status());
    assertEquals(
        HttpStatus.UNAUTHORIZED,
        assertThrows(ApiException.class, () -> Internal.actor(request("0", "CUSTOMER"))).status());
    assertEquals(
        HttpStatus.UNAUTHORIZED,
        assertThrows(ApiException.class, () -> Internal.actor(request("42", " "))).status());
  }

  @Test
  void requireRoleHandlesNullActor() {
    ApiException e =
        assertThrows(ApiException.class, () -> Internal.requireRole(null, "ADMIN"));
    assertEquals(HttpStatus.UNAUTHORIZED, e.status());
  }
}
