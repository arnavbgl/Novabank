package nova.common;

import java.math.BigDecimal;
import java.util.Map;

public final class Dtos {
  private Dtos() {}

  public record Login(String email, String password, String name) {}

  public record Person(long id, String name, String email, String role) {}

  public record Action(
      String kind,
      long id,
      String detail,
      BigDecimal amount,
      String ref,
      String firstName,
      String lastName,
      String governmentIdType,
      String governmentIdNumber,
      String address) {}

  public record JournalEntry(String ref, long src, long dst, BigDecimal amount, String memo) {}

  public record ApiError(String timestamp, int status, String error, String message, String path) {}

  public static Map<String, Object> requestRow(
      String source, Map<String, Object> row, String kind) {
    var out = new java.util.LinkedHashMap<String, Object>();
    if (row != null) {
      out.putAll(row);
    }
    out.put("source", source == null ? "" : source.trim());
    if (kind != null && !kind.isBlank() && out.get("kind") == null) {
      out.put("kind", kind.trim());
    }
    return out;
  }
}
