package nova.identity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {
  @Test
  void locksAfterFiveFailuresAndClearsOnSuccess() {
    var limiter = new LoginRateLimiter();
    String key = "customer@nova.test|127.0.0.1";
    for (int i = 0; i < 4; i++) {
      limiter.recordFailure(key);
      assertFalse(limiter.isLocked(key));
    }
    limiter.recordFailure(key);
    assertTrue(limiter.isLocked(key));
    limiter.recordSuccess(key);
    assertFalse(limiter.isLocked(key));
  }

  @Test
  void keysAreIndependent() {
    var limiter = new LoginRateLimiter();
    for (int i = 0; i < 5; i++) limiter.recordFailure("a@nova.test|127.0.0.1");
    assertTrue(limiter.isLocked("a@nova.test|127.0.0.1"));
    assertFalse(limiter.isLocked("b@nova.test|127.0.0.1"));
  }
}
