package nova.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;

/** Internal service-to-service calls are loopback-only and carry a shared demo key plus actor headers. */
public final class Internal {
  private Internal() {}

  public static String key() {
    return System.getenv().getOrDefault("NOVA_INTERNAL_KEY", "nova-internal-demo");
  }

  public static void require(HttpServletRequest req) {
    if (!key().equals(req.getHeader("X-Internal-Key"))) {
      throw new ApiException(HttpStatus.FORBIDDEN, "Internal access denied");
    }
  }

  public static Dtos.Person actor(HttpServletRequest req) {
    require(req);
    String id = req.getHeader("X-Actor-Id");
    String role = req.getHeader("X-Actor-Role");
    String name = req.getHeader("X-Actor-Name");
    String email = req.getHeader("X-Actor-Email");
    if (id == null || id.isBlank() || role == null || role.isBlank()) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "Actor required");
    }
    long actorId;
    try {
      actorId = Long.parseLong(id.trim());
    } catch (NumberFormatException e) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "Actor required");
    }
    if (actorId <= 0) throw new ApiException(HttpStatus.UNAUTHORIZED, "Actor required");
    return new Dtos.Person(
        actorId,
        name == null ? "" : name.trim(),
        email == null ? "" : email.trim(),
        role.trim());
  }

  public static void requireRole(Dtos.Person p, String... roles) {
    if (p == null) throw ApiException.unauthorized("Actor required");
    if (roles != null) {
      for (String r : roles) if (r != null && r.equals(p.role())) return;
    }
    throw ApiException.forbidden("Insufficient permissions");
  }
}
