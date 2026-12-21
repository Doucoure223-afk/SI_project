package ml.eniabt.si;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest
class SecurityAndAuthTests {

  @Autowired
  MockMvc mockMvc;

  @Autowired
  JdbcTemplate jdbc;

  @Test
  @Transactional
  void validationErrorReturns400JsonInsteadOf403FromErrorDispatch() throws Exception {
    UUID teacherId = UUID.randomUUID();
    jdbc.update("""
        insert into enseignant (id, matricule_enseignant, nom, prenoms, statut)
        values (?, ?, 'Test', 'Validation', 'ACTIF')
        """, teacherId, "ENS-" + teacherId.toString().substring(0, 8));

    String payload = """
        {"teacherId":"%s","login":"oumar.test","email":"Oumar@g","initialPassword":"PasswordValide2026!"}
        """.formatted(teacherId);

    mockMvc.perform(post("/api/admin/teacher-accounts")
            .with(user("admin").authorities(new SimpleGrantedAuthority("ADMIN")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.message").exists());
  }

  @Test
  @Transactional
  void disabledAccountDoesNotLeakExistenceOnWrongPasswordAndExplainsOnRightPassword() throws Exception {
    String login = "disabled-" + UUID.randomUUID().toString().substring(0, 8);
    UUID accountId = UUID.randomUUID();
    jdbc.update("""
        insert into utilisateur (id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, '{noop}ValidPass2026!', 'INACTIF')
        """, accountId, login, login + "@example.test");

    mockMvc.perform(get("/api/auth/me")
            .with(httpBasic(login, "wrong-password")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

    mockMvc.perform(get("/api/auth/me")
            .with(httpBasic(login, "ValidPass2026!")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"))
        .andExpect(jsonPath("$.message").value("Ce compte est désactivé. Contactez l'administration."));
  }

  @Test
  void invalidCredentialsReturnGeneric401() throws Exception {
    mockMvc.perform(get("/api/auth/me")
            .with(httpBasic("inconnu", "mauvais-mot-de-passe")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.message").value("Identifiant ou mot de passe incorrect."));
  }

  @Test
  @Transactional
  void departmentHeadCannotCreateOrValidateAdministrativeEnrollment() throws Exception {
    String login = "chef-" + UUID.randomUUID().toString().substring(0, 8);
    UUID accountId = UUID.randomUUID();
    UUID departmentId = UUID.randomUUID();
    jdbc.update("""
        insert into departement (id, etablissement_id, code, libelle, actif)
        select ?, id, ?, 'Département Test', true from etablissement limit 1
        """, departmentId, "D" + departmentId.toString().substring(0, 6));
    jdbc.update("""
        insert into utilisateur (id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, '{noop}ChefPass2026!', 'ACTIF')
        """, accountId, login, login + "@example.test");
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut)
        select ?, id, current_date from role where code = 'RESPONSABLE_DEPARTEMENT'
        """, accountId);
    jdbc.update("""
        insert into responsabilite_departement (utilisateur_id, departement_id, date_debut, statut)
        values (?, ?, current_date, 'ACTIVE')
        """, accountId, departmentId);

    mockMvc.perform(get("/api/departements/" + departmentId + "/scolarite/inscriptions")
            .with(httpBasic(login, "ChefPass2026!")))
        .andExpect(status().isOk());

    mockMvc.perform(post("/api/departements/" + departmentId + "/scolarite/inscriptions")
            .with(httpBasic(login, "ChefPass2026!"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isForbidden());

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
            "/api/departements/" + departmentId + "/scolarite/inscriptions/" + UUID.randomUUID() + "/validation")
            .with(httpBasic(login, "ChefPass2026!")))
        .andExpect(status().isForbidden());
  }

  @Test
  @Transactional
  void campaignEditAllowedWhenPlannedAndBlockedWhenClosed() throws Exception {
    String login = "chef-camp-" + UUID.randomUUID().toString().substring(0, 8);
    UUID accountId = UUID.randomUUID();
    UUID departmentId = UUID.randomUUID();
    UUID yearId = jdbc.queryForObject("select id from annee_academique limit 1", UUID.class);
    UUID plannedCampaignId = UUID.randomUUID();
    UUID closedCampaignId = UUID.randomUUID();

    jdbc.update("""
        insert into departement (id, etablissement_id, code, libelle, actif)
        select ?, id, ?, 'Département Campagne', true from etablissement limit 1
        """, departmentId, "DC" + departmentId.toString().substring(0, 5));
    jdbc.update("""
        insert into utilisateur (id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, '{noop}ChefPass2026!', 'ACTIF')
        """, accountId, login, login + "@example.test");
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut)
        select ?, id, current_date from role where code = 'RESPONSABLE_DEPARTEMENT'
        """, accountId);
    jdbc.update("""
        insert into responsabilite_departement (utilisateur_id, departement_id, date_debut, statut)
        values (?, ?, current_date, 'ACTIVE')
        """, accountId, departmentId);

    jdbc.update("""
        insert into campagne_saisie
          (id, libelle, annee_id, date_ouverture, date_fermeture, perimetre_json, statut, responsable_id)
        values (?, 'Campagne Planifiée', ?, now() + interval '1 day', now() + interval '10 day',
                jsonb_build_object('departmentId', ?::text), 'PLANIFIEE', ?)
        """, plannedCampaignId, yearId, departmentId.toString(), accountId);
    jdbc.update("""
        insert into campagne_saisie
          (id, libelle, annee_id, date_ouverture, date_fermeture, perimetre_json, statut, responsable_id)
        values (?, 'Campagne Clôturée', ?, now() - interval '10 day', now() - interval '1 day',
                jsonb_build_object('departmentId', ?::text), 'FERMEE', ?)
        """, closedCampaignId, yearId, departmentId.toString(), accountId);

    String updatePayload = """
        {"label":"Campagne Modifiée","academicYearId":"%s","opensAt":"2027-01-01T08:00:00Z","closesAt":"2027-01-15T18:00:00Z"}
        """.formatted(yearId);

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
            "/api/departements/" + departmentId + "/campagnes/" + plannedCampaignId)
            .with(httpBasic(login, "ChefPass2026!"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(updatePayload))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.label").value("Campagne Modifiée"));

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
            "/api/departements/" + departmentId + "/campagnes/" + closedCampaignId)
            .with(httpBasic(login, "ChefPass2026!"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(updatePayload))
        .andExpect(status().isConflict());
  }

  @Test
  @Transactional
  void adminCreatesStudentRecordBlocksDuplicatesAndPerformsAtomicDepartmentHandover() throws Exception {
    String matricule = "ENI-TEST-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    String studentPayload = """
        {"matricule":"%s","nom":"Keita","prenoms":"Salimata","email":"salimata.%s@example.test","telephone":"+223 70 11 22 33"}
        """.formatted(matricule, UUID.randomUUID().toString().substring(0, 6));

    mockMvc.perform(post("/api/admin/students")
            .with(user("etud").authorities(new SimpleGrantedAuthority("ETUDIANT")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(studentPayload))
        .andExpect(status().isForbidden());

    mockMvc.perform(post("/api/admin/students")
            .with(user("admin").authorities(new SimpleGrantedAuthority("ADMIN")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(studentPayload))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.matricule").value(matricule));

    mockMvc.perform(post("/api/admin/students")
            .with(user("admin").authorities(new SimpleGrantedAuthority("ADMIN")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(studentPayload))
        .andExpect(status().isConflict());

    mockMvc.perform(get("/api/admin/students?q=" + matricule)
            .with(user("admin").authorities(new SimpleGrantedAuthority("ADMIN"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].matricule").value(matricule));

    UUID departmentId = UUID.randomUUID();
    UUID oldUserId = UUID.randomUUID();
    UUID newTeacherId = UUID.randomUUID();
    UUID newTeacherUserId = UUID.randomUUID();
    jdbc.update("""
        insert into departement (id, etablissement_id, code, libelle, actif)
        select ?, id, ?, 'Département Passation', true from etablissement limit 1
        """, departmentId, "DP" + departmentId.toString().substring(0, 5));
    jdbc.update("""
        insert into utilisateur (id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, '{noop}Pass2026!', 'ACTIF')
        """, oldUserId, "oldchef-" + UUID.randomUUID().toString().substring(0, 6),
        "oldchef." + UUID.randomUUID().toString().substring(0, 6) + "@example.test");
    jdbc.update("""
        insert into responsabilite_departement (utilisateur_id, departement_id, date_debut, reference_nomination, statut)
        values (?, ?, current_date - 30, 'DEC-2026-001', 'ACTIVE')
        """, oldUserId, departmentId);

    jdbc.update("""
        insert into enseignant (id, matricule_enseignant, nom, prenoms, statut)
        values (?, ?, 'Coulibaly', 'Bakary', 'ACTIF')
        """, newTeacherId, "ENS-" + newTeacherId.toString().substring(0, 8));
    jdbc.update("""
        insert into utilisateur (id, enseignant_id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, ?, '{noop}Pass2026!', 'ACTIF')
        """, newTeacherUserId, newTeacherId, "bakary-" + UUID.randomUUID().toString().substring(0, 6),
        "bakary." + UUID.randomUUID().toString().substring(0, 6) + "@example.test");

    String handoverPayload = """
        {"departmentId":"%s","teacherId":"%s","validFrom":"2026-12-21","appointmentReference":"DEC-2026-099"}
        """.formatted(departmentId, newTeacherId);

    mockMvc.perform(post("/api/admin/department-head-accounts/passation")
            .with(user("admin").authorities(new SimpleGrantedAuthority("ADMIN")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(handoverPayload))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.closedPreviousMandates").value(1))
        .andExpect(jsonPath("$.userId").value(newTeacherUserId.toString()));

    Integer activeCount = jdbc.queryForObject(
        "select count(*) from responsabilite_departement where departement_id = ? and statut = 'ACTIVE'",
        Integer.class, departmentId);
    Integer closedCount = jdbc.queryForObject(
        "select count(*) from responsabilite_departement where departement_id = ? and statut = 'CLOTUREE'",
        Integer.class, departmentId);
    org.junit.jupiter.api.Assertions.assertEquals(1, activeCount);
    org.junit.jupiter.api.Assertions.assertEquals(1, closedCount);
  }
}
