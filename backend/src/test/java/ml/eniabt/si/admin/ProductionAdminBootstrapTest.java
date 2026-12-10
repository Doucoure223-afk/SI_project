package ml.eniabt.si.admin;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

class ProductionAdminBootstrapTest {
  private static final String DEMO_HASH = "{noop}change-me";
  private static final String HASH_QUERY =
      "select mot_de_passe_hash from utilisateur where login = 'admin'";
  private static final String ADMIN_ID_QUERY =
      "select id from utilisateur where login = 'admin'";

  @Test
  void refusesProductionStartupWithoutAnAdminBootstrapSecret() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(HASH_QUERY, String.class)).thenReturn(DEMO_HASH);
    ProductionAdminBootstrap bootstrap =
        new ProductionAdminBootstrap(jdbc, encoder(), "");

    assertThrows(IllegalStateException.class,
        () -> bootstrap.run(new DefaultApplicationArguments(new String[0])));
  }

  @Test
  void replacesTheDemoPasswordWithAHashAndAuditsTheChange() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    PasswordEncoder encoder = encoder();
    UUID adminId = UUID.randomUUID();
    String secret = "Long-production-secret-2026!";
    when(jdbc.queryForObject(HASH_QUERY, String.class)).thenReturn(DEMO_HASH);
    when(jdbc.queryForObject(ADMIN_ID_QUERY, UUID.class)).thenReturn(adminId);
    when(jdbc.update(eq("update utilisateur set mot_de_passe_hash = ? where id = ? and mot_de_passe_hash = ?"),
        any(), eq(adminId), eq(DEMO_HASH))).thenReturn(1);
    ProductionAdminBootstrap bootstrap =
        new ProductionAdminBootstrap(jdbc, encoder, secret);

    bootstrap.run(new DefaultApplicationArguments(new String[0]));

    verify(jdbc).update(eq("update utilisateur set mot_de_passe_hash = ? where id = ? and mot_de_passe_hash = ?"),
        org.mockito.ArgumentMatchers.argThat(hash ->
            hash instanceof String value && encoder.matches(secret, value)),
        eq(adminId), eq(DEMO_HASH));
    verify(jdbc).update(contains("PRODUCTION_ADMIN_BOOTSTRAPPED"), eq(adminId), eq(adminId));
  }

  private PasswordEncoder encoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }
}
