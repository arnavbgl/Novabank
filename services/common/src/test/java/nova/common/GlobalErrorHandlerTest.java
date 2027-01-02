package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.HttpClientErrorException;

class GlobalErrorHandlerTest {
  private final GlobalErrorHandler handler = new GlobalErrorHandler();

  private HttpClientErrorException downstream401(String message) {
    var headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    String body = "{\"timestamp\":\"2026-12-25T00:00:00Z\",\"status\":401,"
        + "\"error\":\"Unauthorized\",\"message\":\"" + message + "\",\"path\":\"/internal/kyc\"}";
    return HttpClientErrorException.create(
        HttpStatus.UNAUTHORIZED, "Unauthorized", headers,
        body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
  }

  private MockHttpServletRequest request() {
    var req = new MockHttpServletRequest();
    req.setRequestURI("/api/state");
    return req;
  }

  @Test
  void internalActorRequired401Becomes502() {
    var response = handler.downstream(downstream401("Actor required"), request());
    assertEquals(502, response.getStatusCode().value());
    var body = (Dtos.ApiError) response.getBody();
    assertNotNull(body);
    assertFalse(body.message().contains("Actor required"));
    assertFalse(body.message().toLowerCase().contains("session"));
  }

  @Test
  void genuineIdentity401sArePreserved() {
    for (String message : new String[] {"Session expired", "Invalid credentials"}) {
      var response = handler.downstream(downstream401(message), request());
      assertEquals(401, response.getStatusCode().value(), message);
      assertTrue(new String((byte[]) response.getBody(), StandardCharsets.UTF_8)
          .contains(message));
    }
  }

  @Test
  void otherDownstreamErrorsPassThrough() {
    var headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    var badRequest = HttpClientErrorException.create(
        HttpStatus.BAD_REQUEST, "Bad Request", headers,
        "{\"message\":\"mobileOtp: incorrect OTP\"}".getBytes(StandardCharsets.UTF_8),
        StandardCharsets.UTF_8);
    var response = handler.downstream(badRequest, request());
    assertEquals(400, response.getStatusCode().value());
    assertTrue(new String((byte[]) response.getBody(), StandardCharsets.UTF_8)
        .contains("mobileOtp"));
  }

  @Test
  void wrongMethodIs405WithAllowHeaderNot500() {
    var response = handler.methodNotAllowed(
        new org.springframework.web.HttpRequestMethodNotSupportedException(
            "DELETE", java.util.List.of("GET", "POST")),
        request());
    assertEquals(405, response.getStatusCode().value());
    assertNotNull(response.getHeaders().getAllow());
    assertTrue(response.getHeaders().getAllow().contains(org.springframework.http.HttpMethod.GET));
    assertNotNull(response.getBody());
    assertEquals(405, response.getBody().status());
  }

  @Test
  void wrongContentTypeIs415Not500() {
    var response = handler.unsupportedMediaType(
        new org.springframework.web.HttpMediaTypeNotSupportedException(
            MediaType.TEXT_PLAIN, java.util.List.of(MediaType.APPLICATION_JSON)),
        request());
    assertEquals(415, response.getStatusCode().value());
    assertNotNull(response.getBody());
    assertEquals(415, response.getBody().status());
  }

  @Test
  void wrongParameterTypeIs400Not500AndDoesNotEchoValue() {
    var response = handler.typeMismatch(
        new org.springframework.web.method.annotation.MethodArgumentTypeMismatchException(
            "abc123", Long.class, "accountId", null, new NumberFormatException("abc123")),
        request());
    assertEquals(400, response.getStatusCode().value());
    assertNotNull(response.getBody());
    assertEquals(400, response.getBody().status());
    assertTrue(response.getBody().message().contains("accountId"));
    assertFalse(response.getBody().message().contains("abc123"));
  }

  @Test
  void unknownRouteIs404Not500() {
    var response = handler.notFound(
        new org.springframework.web.servlet.resource.NoResourceFoundException(
            org.springframework.http.HttpMethod.GET, "api/no-such-endpoint"),
        request());
    assertEquals(404, response.getStatusCode().value());
    assertNotNull(response.getBody());
    assertEquals(404, response.getBody().status());
  }
}
