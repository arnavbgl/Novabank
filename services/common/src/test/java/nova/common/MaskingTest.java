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
  void handlesShortAndPaddedValues() {
    assertEquals("12", Masking.last4(" 12 "));
    assertEquals("", Masking.masked("   "));
    assertEquals("••••1234", Masking.masked(" 123456781234 "));
  }

  @Test
  void shortValuesAreMaskedInFull() {
    assertEquals("••••", Masking.masked("12"));
    assertEquals("••••", Masking.masked("1234"));
    assertEquals("••••2345", Masking.masked("12345"));
  }

  @Test
  void hashRejectsBlankValues() {
    assertThrows(IllegalArgumentException.class, () -> Masking.sha256(null));
    assertThrows(IllegalArgumentException.class, () -> Masking.sha256("   "));
  }

  @Test
  void hashIsStableAndNotPlaintext() {
    String hash = Masking.sha256("ABCDE1234F");
    assertEquals(64, hash.length());
    assertEquals(hash, Masking.sha256("abcde1234f"));
    assertFalse(hash.contains("ABCDE"));
  }
}
