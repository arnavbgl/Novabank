package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MaskingTest {
  @Test
  void masksAllButLastFour() {
    assertEquals("••••1234", Masking.masked("ABCDE1234F".substring(0, 9) + "1234"));
    assertEquals("1234", Masking.last4("123456781234"));
    assertEquals("", Masking.masked(null));
  }

  @Test
  void hashIsStableAndNotPlaintext() {
    String hash = Masking.sha256("ABCDE1234F");
    assertEquals(64, hash.length());
    assertEquals(hash, Masking.sha256("abcde1234f"));
    assertFalse(hash.contains("ABCDE"));
  }
}
