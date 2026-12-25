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
    if (id == null || role == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "Actor required");
    return new Dtos.Person(Long.parseLong(id), name == null ? "" : name, email == null ? "" : email, role);
  }

  public static void requireRole(Dtos.Person p, String... roles) {
    for (String r : roles) if (r.equals(p.role())) return;
    throw ApiException.forbidden("Insufficient permissions");
  }
}
