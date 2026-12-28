package nova.common;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DtosTest {
  @Test
  void requestRowHandlesNullRow() {
    Map<String, Object> out = Dtos.requestRow("kyc", null, "ACCOUNT_OPENING");
    assertEquals("kyc", out.get("source"));
    assertEquals("ACCOUNT_OPENING", out.get("kind"));
  }

  @Test
  void requestRowDoesNotMutateOriginalRow() {
    Map<String, Object> row = new HashMap<>(Map.of("id", 7L));
    Map<String, Object> out = Dtos.requestRow(" cards ", row, "CARD_REQUEST");
    assertEquals(Map.of("id", 7L), row);
    assertEquals("cards", out.get("source"));
    assertEquals("CARD_REQUEST", out.get("kind"));
  }

  @Test
  void requestRowKeepsExistingKindAndSkipsBlankKind() {
    Map<String, Object> out =
        Dtos.requestRow(null, Map.of("kind", "LOAN"), "CARD_REQUEST");
    assertEquals("", out.get("source"));
    assertEquals("LOAN", out.get("kind"));
    assertFalse(Dtos.requestRow("kyc", Map.of(), "  ").containsKey("kind"));
  }
}
