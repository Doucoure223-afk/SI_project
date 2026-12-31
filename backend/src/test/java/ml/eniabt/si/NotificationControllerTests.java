package ml.eniabt.si;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NotificationControllerTests {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

  @DynamicPropertySource
  static void registerDatasource(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
  }

  @Autowired
  MockMvc mockMvc;

  @Autowired
  JdbcTemplate jdbc;

  @Test
  void userCanListFilterHidePreserveArchiveAndRestoreOwnNotifications() throws Exception {
    UUID adminUserId = jdbc.queryForObject(
        "select id from utilisateur where login = 'admin'", UUID.class);
    String otherLogin = "notif_other_" + UUID.randomUUID().toString().substring(0, 6);
    UUID otherUserId = UUID.randomUUID();
    jdbc.update("""
        insert into utilisateur (id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, '$2a$10$7EqJtq98hPqEX7fNZaFWoO5vJ6dL8R8bZ7xQ4e7X9Z5J6dL8R8bZ7', 'ACTIF')
        """, otherUserId, otherLogin, otherLogin + "@eniabt.ml");
    UUID notifId = UUID.randomUUID();
    jdbc.update("""
        insert into notification_portail (id, utilisateur_id, canal, titre, message, objet_type)
        values (?, ?, 'PORTAIL', 'Délibération S1 prête', 'Les résultats S1 sont prêts.', 'DELIBERATION')
        """, notifId, adminUserId);

    // 1. Visible dans la boîte active avec filtre par type
    mockMvc.perform(get("/api/notifications?vue=ACTIVES&type=DELIBERATION")
            .with(httpBasic("admin", "change-me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id", hasItem(notifId.toString())))
        .andExpect(jsonPath("$.unreadCount").isNumber());

    // 2. Un autre utilisateur ne peut pas masquer cette notification
    mockMvc.perform(put("/api/notifications/" + notifId + "/masquage")
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(otherLogin)))
        .andExpect(status().isNotFound());

    // 3. Le destinataire efface/masque de sa vue active : retirée d'ACTIVES, conservée dans ARCHIVES
    mockMvc.perform(put("/api/notifications/" + notifId + "/masquage")
            .with(httpBasic("admin", "change-me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hidden").value(true))
        .andExpect(jsonPath("$.archived").value(true));

    mockMvc.perform(get("/api/notifications?vue=ACTIVES")
            .with(httpBasic("admin", "change-me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id", not(hasItem(notifId.toString()))));

    mockMvc.perform(get("/api/notifications?vue=ARCHIVES")
            .with(httpBasic("admin", "change-me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id", hasItem(notifId.toString())));

    // 4. Restauration depuis les archives vers la boîte active
    mockMvc.perform(put("/api/notifications/" + notifId + "/restauration")
            .with(httpBasic("admin", "change-me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hidden").value(false));

    mockMvc.perform(get("/api/notifications?vue=ACTIVES")
            .with(httpBasic("admin", "change-me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[*].id", hasItem(notifId.toString())));
  }
}
