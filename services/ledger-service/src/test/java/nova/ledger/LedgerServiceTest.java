package nova.ledger;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import nova.common.ApiException;
import nova.common.Dtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class LedgerServiceTest {
  private LedgerService ledger;

  @BeforeEach
  void setUp() {
    var ds = new DriverManagerDataSource(
        "jdbc:h2:mem:ledger-test-" + System.nanoTime() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
    ledger = new LedgerService(new JdbcTemplate(ds));
    ledger.initSchema();
    ledger.post(new Dtos.JournalEntry("seed", 0, 10001, new BigDecimal("1000"), "Opening"));
  }

  @Test
  void transferMovesMoneyAndUpdatesBalances() {
    ledger.post(new Dtos.JournalEntry("t1", 10001, 10002, new BigDecimal("250"), "Transfer"));
    assertEquals(0, new BigDecimal("750").compareTo(ledger.balance(10001)));
    assertEquals(0, new BigDecimal("250").compareTo(ledger.balance(10002)));
  }

  @Test
  void sameReferenceIsIdempotent() {
    var entry = new Dtos.JournalEntry("t2", 10001, 10002, new BigDecimal("100"), "Transfer");
    ledger.post(entry);
    ledger.post(entry);
    ledger.post(entry);
    assertEquals(0, new BigDecimal("900").compareTo(ledger.balance(10001)));
    assertEquals(1, ledger.history(10002, 50, 0).size());
  }

  @Test
  void sameReferenceDifferentDetailsConflicts() {
    ledger.post(new Dtos.JournalEntry("t3", 10001, 10002, new BigDecimal("100"), "Transfer"));
    assertThrows(ApiException.class, () ->
        ledger.post(new Dtos.JournalEntry("t3", 10001, 10002, new BigDecimal("101"), "Transfer")));
  }

  @Test
  void insufficientFundsRejected() {
    assertThrows(ApiException.class, () ->
        ledger.post(new Dtos.JournalEntry("t4", 10001, 10002, new BigDecimal("1001"), "Transfer")));
    assertEquals(0, new BigDecimal("1000").compareTo(ledger.balance(10001)));
  }

  @Test
  void historyIsPaginated() {
    for (int i = 0; i < 5; i++) {
      ledger.post(new Dtos.JournalEntry("p" + i, 10001, 10002, BigDecimal.ONE, "Transfer"));
    }
    assertEquals(2, ledger.history(10001, 2, 0).size());
    assertEquals(2, ledger.history(10001, 2, 2).size());
  }
}
