package nova.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class Masking {
  private Masking() {}

  public static String last4(String value) {
    if (value == null) return "";
    String v = value.trim();
    return v.length() <= 4 ? v : v.substring(v.length() - 4);
  }

  public static String masked(String value) {
    if (value == null || value.isBlank()) return "";
    // Never reveal a short value in full: with four or fewer characters the
    // "last four" would be the entire secret, so mask it completely.
    if (value.trim().length() <= 4) return "••••";
    return "••••" + last4(value);
  }

  public static String sha256(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Value to hash must not be blank");
    }
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.trim().toUpperCase().getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
