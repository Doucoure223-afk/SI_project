package ml.eniabt.si.config;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Limitation en mémoire des tentatives répétées d'authentification échouées.
 */
@Service
public class AuthThrottleService {
  private static final Duration LOCK_DURATION = Duration.ofMinutes(5);
  private final int maxFailedAttempts;
  private final ConcurrentHashMap<String, AttemptState> attempts = new ConcurrentHashMap<>();

  public AuthThrottleService(
      @Value("${app.security.max-failed-attempts:8}") int maxFailedAttempts) {
    this.maxFailedAttempts = Math.max(3, maxFailedAttempts);
  }

  public boolean isBlocked(String login, String clientIp) {
    AttemptState state = attempts.get(key(login, clientIp));
    if (state == null || state.blockedUntil() == null) {
      return false;
    }
    if (Instant.now().isAfter(state.blockedUntil())) {
      attempts.remove(key(login, clientIp));
      return false;
    }
    return true;
  }

  public void recordFailure(String login, String clientIp) {
    String key = key(login, clientIp);
    attempts.compute(key, (ignored, current) -> {
      Instant now = Instant.now();
      if (current != null && current.blockedUntil() != null && now.isAfter(current.blockedUntil())) {
        current = null;
      }
      int nextCount = (current == null ? 0 : current.failures()) + 1;
      Instant blockedUntil = nextCount >= maxFailedAttempts ? now.plus(LOCK_DURATION) : null;
      return new AttemptState(nextCount, blockedUntil);
    });
  }

  public void recordSuccess(String login, String clientIp) {
    attempts.remove(key(login, clientIp));
  }

  private String key(String login, String clientIp) {
    String normalizedLogin = login == null ? "" : login.trim().toLowerCase();
    String normalizedIp = clientIp == null ? "" : clientIp.trim();
    return normalizedLogin + "|" + normalizedIp;
  }

  private record AttemptState(int failures, Instant blockedUntil) {}
}
