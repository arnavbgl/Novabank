package nova.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Per email+IP login throttling: 5 failures in 10 minutes locks the key for 15 minutes. */
@Component
public class LoginRateLimiter {
  static final int MAX_FAILURES = 5;
  static final Duration WINDOW = Duration.ofMinutes(10);
  static final Duration LOCKOUT = Duration.ofMinutes(15);

  private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
  private final Map<String, Instant> lockedUntil = new ConcurrentHashMap<>();

  public boolean isLocked(String key) {
    Instant until = lockedUntil.get(key);
    if (until == null) return false;
    if (Instant.now().isAfter(until)) {
      lockedUntil.remove(key);
      failures.remove(key);
      return false;
    }
    return true;
  }

  public void recordFailure(String key) {
    Instant now = Instant.now();
    Deque<Instant> deque = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
    synchronized (deque) {
      while (!deque.isEmpty() && deque.peekFirst().isBefore(now.minus(WINDOW))) deque.pollFirst();
      deque.addLast(now);
      if (deque.size() >= MAX_FAILURES) lockedUntil.put(key, now.plus(LOCKOUT));
    }
  }

  public void recordSuccess(String key) {
    failures.remove(key);
    lockedUntil.remove(key);
  }
}
