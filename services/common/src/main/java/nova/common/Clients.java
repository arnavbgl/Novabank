package nova.common;

import java.util.Map;
import org.springframework.web.client.RestClient;

/** Small REST client helpers with the internal key and actor headers attached. */
public final class Clients {
  private Clients() {}

  public static String url(String env, int defaultPort) {
    return urlValue(System.getenv(env), defaultPort);
  }

  static String urlValue(String configured, int defaultPort) {
    if (configured == null || configured.isBlank()) {
      return "http://127.0.0.1:" + defaultPort;
    }
    String trimmed = configured.trim().replaceAll("/+$", "");
    return trimmed.isEmpty() ? "http://127.0.0.1:" + defaultPort : trimmed;
  }

  public static RestClient client(String base) {
    return RestClient.create(base);
  }

  public static RestClient.RequestBodySpec post(RestClient c, String uri, Dtos.Person actor) {
    var spec = c.post().uri(uri).header("X-Internal-Key", Internal.key());
    if (actor != null) {
      spec = spec.header("X-Actor-Id", String.valueOf(actor.id()))
          .header("X-Actor-Role", actor.role())
          .header("X-Actor-Name", actor.name())
          .header("X-Actor-Email", actor.email());
    }
    return spec;
  }

  public static RestClient.RequestHeadersSpec<?> get(RestClient c, String uri, Dtos.Person actor) {
    var spec = c.get().uri(uri).header("X-Internal-Key", Internal.key());
    if (actor != null) {
      spec = spec.header("X-Actor-Id", String.valueOf(actor.id()))
          .header("X-Actor-Role", actor.role())
          .header("X-Actor-Name", actor.name())
          .header("X-Actor-Email", actor.email());
    }
    return spec;
  }

  public static Map audit(String operation, long target, String outcome, String detail) {
    return Map.of(
        "operation", clean(operation),
        "target", target,
        "outcome", clean(outcome),
        "detail", clean(detail));
  }

  private static String clean(String value) {
    return value == null ? "" : value.trim();
  }
}
