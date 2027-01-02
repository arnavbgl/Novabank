package nova.common;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalErrorHandler {
  @ExceptionHandler(ApiException.class)
  ResponseEntity<Dtos.ApiError> api(ApiException e, HttpServletRequest req) {
    return body(e.status(), e.getMessage(), req);
  }

  @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
  ResponseEntity<Dtos.ApiError> uploadTooLarge(Exception e, HttpServletRequest req) {
    return body(HttpStatus.BAD_REQUEST,
        "Upload too large: each document must be at most 5 MB", req);
  }

  @ExceptionHandler({
      org.springframework.web.multipart.MultipartException.class,
      org.springframework.web.bind.MissingServletRequestParameterException.class,
      org.springframework.http.converter.HttpMessageNotReadableException.class})
  ResponseEntity<Dtos.ApiError> malformed(Exception e, HttpServletRequest req) {
    return body(HttpStatus.BAD_REQUEST, "Malformed request: check the form fields and files", req);
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Dtos.ApiError> status(ResponseStatusException e, HttpServletRequest req) {
    var status = HttpStatus.valueOf(e.getStatusCode().value());
    return body(status, e.getReason() == null ? status.getReasonPhrase() : e.getReason(), req);
  }

  /**
   * Downstream errors pass through, except internal 401s: a service-to-service
   * "Actor required" (or similar) is a backend wiring problem, not the user's
   * session expiring, so it must not reach the browser as 401. Genuine identity
   * 401s ("Session expired", "Invalid credentials") are preserved.
   */
  @ExceptionHandler(HttpClientErrorException.class)
  public ResponseEntity<?> downstream(HttpClientErrorException e, HttpServletRequest req) {
    if (e.getStatusCode().value() == HttpStatus.UNAUTHORIZED.value()
        && !isGenuineAuthFailure(e.getResponseBodyAsString())) {
      return body(HttpStatus.BAD_GATEWAY,
          "A banking service could not complete the request. Please try again.", req);
    }
    return ResponseEntity.status(e.getStatusCode())
        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
        .body(e.getResponseBodyAsByteArray());
  }

  private boolean isGenuineAuthFailure(String responseBody) {
    if (responseBody == null) return false;
    try {
      String message = new com.fasterxml.jackson.databind.ObjectMapper()
          .readTree(responseBody).path("message").asText("");
      return message.equals("Session expired") || message.equals("Invalid credentials");
    } catch (Exception parseFailure) {
      return false;
    }
  }

  // Without these, a wrong-method or wrong-content-type call fell through to the
  // generic handler below and surfaced as a misleading 500.
  @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
  ResponseEntity<Dtos.ApiError> methodNotAllowed(
      org.springframework.web.HttpRequestMethodNotSupportedException e, HttpServletRequest req) {
    var response = body(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed for this endpoint", req);
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
        .headers(headers -> {
          if (e.getSupportedHttpMethods() != null) headers.setAllow(e.getSupportedHttpMethods());
        })
        .body(response.getBody());
  }

  @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
  ResponseEntity<Dtos.ApiError> unsupportedMediaType(
      org.springframework.web.HttpMediaTypeNotSupportedException e, HttpServletRequest req) {
    return body(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
        "Unsupported media type: send JSON or the documented form data", req);
  }

  // A value of the wrong type in the path or query (e.g. a non-numeric id) is
  // a client error, not a server fault; without this it fell through to 500.
  // The parameter name is safe to report, the submitted value is not echoed.
  @ExceptionHandler(
      org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
  ResponseEntity<Dtos.ApiError> typeMismatch(
      org.springframework.web.method.annotation.MethodArgumentTypeMismatchException e,
      HttpServletRequest req) {
    return body(HttpStatus.BAD_REQUEST, "Invalid value for parameter '" + e.getName() + "'", req);
  }

  // An unknown route is a client error, not a server fault; without this it
  // fell through to the generic handler below and surfaced as a misleading 500.
  @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
  ResponseEntity<Dtos.ApiError> notFound(
      org.springframework.web.servlet.resource.NoResourceFoundException e,
      HttpServletRequest req) {
    return body(HttpStatus.NOT_FOUND, "No such endpoint", req);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Dtos.ApiError> generic(Exception e, HttpServletRequest req) {
    return body(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to complete request", req);
  }

  private ResponseEntity<Dtos.ApiError> body(HttpStatus status, String message, HttpServletRequest req) {
    return ResponseEntity.status(status)
        .body(new Dtos.ApiError(
            Instant.now().toString(), status.value(), status.getReasonPhrase(), message, req.getRequestURI()));
  }
}
