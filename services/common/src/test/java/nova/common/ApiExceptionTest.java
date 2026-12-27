package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiExceptionTest {
  @Test
  void factoriesCarryStatusAndMessage() {
    assertEquals(HttpStatus.BAD_REQUEST, ApiException.badRequest("Bad input").status());
    assertEquals(HttpStatus.UNAUTHORIZED, ApiException.unauthorized("Session expired").status());
    assertEquals(HttpStatus.FORBIDDEN, ApiException.forbidden("Not allowed").status());
    assertEquals(HttpStatus.NOT_FOUND, ApiException.notFound("Account not found").status());
    assertEquals(HttpStatus.CONFLICT, ApiException.conflict("Already exists").status());
    assertEquals("Account not found", ApiException.notFound(" Account not found ").getMessage());
  }

  @Test
  void blankMessageFallsBackToReasonPhrase() {
    assertEquals("Bad Request", ApiException.badRequest("   ").getMessage());
    assertEquals("Not Found", ApiException.notFound(null).getMessage());
  }

  @Test
  void nullStatusFallsBackToInternalServerError() {
    ApiException e = new ApiException(null, null);
    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, e.status());
    assertEquals("Internal Server Error", e.getMessage());
  }

  @Test
  void checkThrowsOnlyWhenConditionFails() {
    assertDoesNotThrow(() -> ApiException.check(true, "unused"));
    ApiException e = assertThrows(ApiException.class, () -> ApiException.check(false, "Amount must be positive"));
    assertEquals(HttpStatus.BAD_REQUEST, e.status());
  }
}
