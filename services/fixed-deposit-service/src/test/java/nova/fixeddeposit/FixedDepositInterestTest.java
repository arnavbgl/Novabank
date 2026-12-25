package nova.fixeddeposit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FixedDepositInterestTest {
  @Test
  void fullYearInterestAtSixPointFivePercent() {
    var interest = FixedDepositController.accruedInterest(
        new BigDecimal("100000"), LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1));
    assertEquals(0, new BigDecimal("6500.00").compareTo(interest));
  }

  @Test
  void sameDayRedemptionEarnsNothing() {
    var interest = FixedDepositController.accruedInterest(
        new BigDecimal("100000"), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1));
    assertEquals(0, BigDecimal.ZERO.compareTo(interest));
  }
}
