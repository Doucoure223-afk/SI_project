package ml.eniabt.si;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.http.MediaType;

@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest
class EniabtSiApiApplicationTests {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	ObjectMapper objectMapper = new ObjectMapper();

	@Test
	void contextLoads() {
	}

	@Test
	void departmentalOverviewRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/overview"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void departmentRoleWithoutDepartmentResponsibilityIsForbidden() throws Exception {
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/overview")
				.with(user("staff").authorities(new SimpleGrantedAuthority("RESPONSABLE_DEPARTEMENT"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void publicDepartmentPickerDoesNotRequireAuthentication() throws Exception {
		mockMvc.perform(get("/api/referentiel/departements"))
				.andExpect(status().isOk());
	}

	@Test
	@Transactional
	void teacherPortalUsesTheLinkedTeacherIdentityAndRequiresTeacherRole() throws Exception {
		String login = "teacher-" + UUID.randomUUID().toString().substring(0, 8);
		UUID teacherId = UUID.randomUUID();
		UUID accountId = UUID.randomUUID();
		jdbc.update("""
			insert into enseignant (id, matricule_enseignant, nom, prenoms, statut)
			values (?, ?, 'Test', 'Enseignant', 'ACTIF')
			""", teacherId, "ENS-" + teacherId.toString().substring(0, 8));
		jdbc.update("""
			insert into utilisateur (id, enseignant_id, login, email, mot_de_passe_hash, statut)
			values (?, ?, ?, ?, '{noop}teacher-test-password', 'ACTIF')
			""", accountId, teacherId, login, login + "@example.test");
		jdbc.update("""
			insert into utilisateur_role (utilisateur_id, role_id, date_debut)
			select ?, id, current_date from role where code = 'ENSEIGNANT'
			""", accountId);

		mockMvc.perform(get("/api/enseignants/me/profil"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/enseignants/me/profil")
				.with(httpBasic(login, "teacher-test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(teacherId.toString()));
		mockMvc.perform(get("/api/enseignants/me/cours")
				.with(httpBasic(login, "teacher-test-password")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/enseignants/me/evaluations")
				.with(httpBasic(login, "teacher-test-password")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/enseignants/me/emploi-du-temps")
				.with(httpBasic(login, "teacher-test-password")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/enseignants/me/profil")
				.with(user("admin").authorities(new SimpleGrantedAuthority("ADMIN"))))
				.andExpect(status().isForbidden());
	}

	@Test
	@Transactional
	void studentEnrollmentWorkflowIsDepartmentScopedAndValidatesIntoProgramCourses() throws Exception {
		String base = "/api/departements/00000000-0000-0000-0000-000000000010/scolarite";
		mockMvc.perform(get(base + "/inscriptions"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get(base + "/inscriptions")
				.with(user("chef").authorities(new SimpleGrantedAuthority("RESPONSABLE_DEPARTEMENT"))))
				.andExpect(status().isForbidden());

		String suffix = UUID.randomUUID().toString().substring(0, 8);
		String created = mockMvc.perform(post(base + "/inscriptions")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"nom":"Test","prenoms":"Scolarité","email":"scolarite-%s@example.test",
					 "promotionId":"00000000-0000-0000-0000-000000000041",
					 "programId":"00000000-0000-0000-0000-000000000050",
					 "enrolledAt":"2026-10-10"}
					""".formatted(suffix)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("BROUILLON"))
				.andExpect(jsonPath("$.matricule").value(org.hamcrest.Matchers.matchesPattern("ENI-2026-\\d{6}")))
				.andReturn().getResponse().getContentAsString();
		UUID enrollmentId = UUID.fromString(objectMapper.readTree(created).get("enrollmentId").asText());
		UUID studentId = UUID.fromString(objectMapper.readTree(created).get("studentId").asText());
		String studentMatricule = objectMapper.readTree(created).get("matricule").asText();
		org.junit.jupiter.api.Assertions.assertEquals(0,
				jdbc.queryForObject("select count(*) from inscription_ec where inscription_id = ?",
						Integer.class, enrollmentId));

		mockMvc.perform(put(base + "/inscriptions/" + enrollmentId + "/validation")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("VALIDEE"))
				.andExpect(jsonPath("$.coursesEnrolled").value(1));
		mockMvc.perform(get("/api/admin/students").queryParam("q", studentMatricule)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(studentId.toString()))
				.andExpect(jsonPath("$[0].numero_inscription").value(org.hamcrest.Matchers.notNullValue()))
				.andExpect(jsonPath("$[0].academic_year").value(org.hamcrest.Matchers.notNullValue()))
				.andExpect(jsonPath("$[0].programme_code").value(org.hamcrest.Matchers.notNullValue()));
		org.junit.jupiter.api.Assertions.assertEquals(1,
				jdbc.queryForObject("select count(*) from inscription_ec where inscription_id = ?",
						Integer.class, enrollmentId));
		org.junit.jupiter.api.Assertions.assertEquals("ACTIF",
				jdbc.queryForObject("select statut from etudiant where id = ?", String.class, studentId));
		org.junit.jupiter.api.Assertions.assertEquals(1,
				jdbc.queryForObject("select count(*) from affectation_classe where inscription_id = ? and date_fin is null",
						Integer.class, enrollmentId));

		UUID targetClassId = UUID.randomUUID();
		UUID targetProgramId = UUID.randomUUID();
		UUID targetPromotionId = UUID.randomUUID();
		UUID targetProgramUnitId = UUID.randomUUID();
		UUID targetCourseUnitId = UUID.randomUUID();
		String transferSuffix = suffix.toUpperCase();
		jdbc.update("""
			insert into classe (id, code, libelle, cycle, niveau, actif)
			values (?, ?, 'Licence 2 transfert', 'Licence', 'L2', true)
			""", targetClassId, "L2-T-" + transferSuffix);
		jdbc.update("""
			insert into programme_pedagogique
			  (id, filiere_id, classe_id, code, version, date_effet_debut, statut)
			values (?, '00000000-0000-0000-0000-000000000030', ?, ?, '2026.1', '2026-10-01', 'ACTIF')
			""", targetProgramId, targetClassId, "LIC-T-" + transferSuffix);
		jdbc.update("""
			insert into promotion (id, classe_id, annee_id, code, libelle, statut)
			values (?, ?, '00000000-0000-0000-0000-000000000020', ?, 'Promotion transfert', 'ACTIVE')
			""", targetPromotionId, targetClassId, "PROM-T-" + transferSuffix);
		jdbc.update("""
			insert into programme_ue (id, programme_id, ue_id, ordre, credits_programme)
			values (?, ?, '00000000-0000-0000-0000-000000000060', 1, 6)
			""", targetProgramUnitId, targetProgramId);
		jdbc.update("""
			insert into ue_element (id, programme_ue_id, ec_id, ordre, credits_ec_dans_ue)
			values (?, ?, '00000000-0000-0000-0000-000000000061', 1, 6)
			""", targetCourseUnitId, targetProgramUnitId);
		mockMvc.perform(post(base + "/inscriptions/" + enrollmentId + "/transferts")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"programId":"%s","promotionId":"%s","effectiveOn":"2027-01-15","reason":"Réorientation validée"}
					""".formatted(targetProgramId, targetPromotionId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("TRANSFEREE"));
		org.junit.jupiter.api.Assertions.assertEquals(2,
				jdbc.queryForObject("select count(*) from inscription_ec where inscription_id = ?",
						Integer.class, enrollmentId));
		org.junit.jupiter.api.Assertions.assertEquals(1,
				jdbc.queryForObject("""
					select count(*) from affectation_classe
					where inscription_id = ? and date_fin = '2027-01-14'
					""", Integer.class, enrollmentId));
		org.junit.jupiter.api.Assertions.assertEquals(targetProgramId,
				jdbc.queryForObject("select programme_id from inscription_pedagogique where id = ?",
						UUID.class, enrollmentId));
	}

	@Test
	void createDepartmentProgrammeRequiresDepartmentAuthorization() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/programmes")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"code":"TEST-UNAUTH","version":"1","filiereId":"00000000-0000-0000-0000-000000000030","classeId":"00000000-0000-0000-0000-000000000040","effectiveFrom":"2026-10-01","status":"BROUILLON"}
					"""))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void administratorCanCreateDraftDepartmentProgramme() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/programmes")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"code":"TEST-GIT","version":"test-1","filiereId":"00000000-0000-0000-0000-000000000030","classeId":"00000000-0000-0000-0000-000000000040","effectiveFrom":"2026-10-01","status":"BROUILLON"}
					"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("created"));
	}

	@Test
	void activeProgrammeCannotBeCreatedBeforeInstitutionalActivationDelegationIsApproved() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/programmes")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"code":"TEST-ACTIVE","version":"test-1","filiereId":"00000000-0000-0000-0000-000000000030","classeId":"00000000-0000-0000-0000-000000000040","effectiveFrom":"2026-10-01","status":"ACTIF"}
					"""))
				.andExpect(status().isBadRequest());
	}


	@Test
	void departmentManagerCannotAdministrativelyAttachTeacher() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/interventions")
				.with(user("chef").authorities(new SimpleGrantedAuthority("RESPONSABLE_DEPARTEMENT")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"teacherId":"00000000-0000-0000-0000-000000000080","validFrom":"2026-10-01","nature":"PEDAGOGIQUE"}
					"""))
				.andExpect(status().isForbidden());
	}

	@Test
	void teacherDepartmentLinkIsForbiddenWithoutInstitutionalDelegation() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/interventions")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isForbidden());
	}

	@Test
	void departmentTeachingAssignmentRequiresDepartmentResponsibility() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/affectations")
				.with(user("chef").authorities(new SimpleGrantedAuthority("RESPONSABLE_DEPARTEMENT")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"teacherId":"00000000-0000-0000-0000-000000000080","courseUnitId":"00000000-0000-0000-0000-000000000063","duty":"LECTURER","validFrom":"2026-10-01","validUntil":null}
					"""))
				.andExpect(status().isForbidden());
	}

	@Test
	void departmentAdministratorCanCreateTeachingAssignmentForLinkedTeacher() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/affectations")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"teacherId":"00000000-0000-0000-0000-000000000080","courseUnitId":"00000000-0000-0000-0000-000000000063","duty":"LECTURER","validFrom":"2026-10-02","validUntil":null}
					"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("created"));
	}

	@Test
	void studentDirectoryIsRestrictedToAdministrators() throws Exception {
		mockMvc.perform(get("/api/etudiants"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void unsafeUnscopedAcademicWorkflowEndpointsAreDisabled() throws Exception {
		mockMvc.perform(post("/api/workflows/evaluations/00000000-0000-0000-0000-000000000050/calculate")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/workflows/demandes")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"studentId":"00000000-0000-0000-0000-000000000070",
					 "typeId":"00000000-0000-0000-0000-000000000090",
					 "subject":"Demande historique"}
					"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/workflows/releves/00000000-0000-0000-0000-000000000070")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isForbidden());
	}

	@Test
	void departmentWorkflowEndpointsRequireDepartmentAuthorization() throws Exception {
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/workflows/references"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/campagnes")
				.with(user("chef").authorities(new SimpleGrantedAuthority("RESPONSABLE_DEPARTEMENT"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void administratorCanReadDepartmentWorkflowReferencesAndReports() throws Exception {
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/workflows/references")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.academicYears[0].label").value("2026-2027"))
				.andExpect(jsonPath("$.evaluationTypes").isArray());
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/rapports")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.department.code").value("INFO"))
				.andExpect(jsonPath("$.activePrograms").value(1));
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/overview")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.roleLabel").value("Administrateur"));
	}

	@Test
	void studentAccountCanSubmitAndOnlyReadItsOwnDepartmentRequests() throws Exception {
		String requestsPath = "/api/etudiants/me/demandes";
		mockMvc.perform(get(requestsPath)).andExpect(status().isUnauthorized());
		mockMvc.perform(get(requestsPath + "/references").with(httpBasic("admin", "change-me")))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/admin/student-accounts/options").with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].matricule").value("ENI-2026-001"));
		mockMvc.perform(get("/api/admin/utilisateur").with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].mot_de_passe_hash").doesNotExist());
		mockMvc.perform(post("/api/admin/utilisateur")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"login\":\"invalide\"}"))
				.andExpect(status().isConflict());
		mockMvc.perform(post("/api/admin/student-accounts")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"studentId":"00000000-0000-0000-0000-000000000070",
					 "login":"aminata.student","email":"aminata.student@example.test",
					 "initialPassword":"Etudiant-test-2026!"}
					"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("ETUDIANT"));

		mockMvc.perform(put("/api/admin/student-accounts/00000000-0000-0000-0000-000000000070/password")
					.with(httpBasic("admin", "change-me"))
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
						{"initialPassword":"Etudiant-reinitialise-2026!"}
						"""))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.mot_de_passe_hash").doesNotExist());
		mockMvc.perform(get(requestsPath)
					.with(httpBasic("aminata.student", "Etudiant-test-2026!")))
					.andExpect(status().isUnauthorized());

		UUID requestTypeId = jdbc.queryForObject(
				"select id from type_demande where code = 'ATTESTATION_SCOLARITE'", UUID.class);
		String request = """
			{"typeId":"%s","subject":"Attestation de scolarité",
			 "description":"Attestation pour mon dossier.","departmentId":"00000000-0000-0000-0000-000000000010",
			 "academicYearId":"00000000-0000-0000-0000-000000000020"}
			""".formatted(requestTypeId);
		mockMvc.perform(post(requestsPath)
				.with(httpBasic("aminata.student", "Etudiant-reinitialise-2026!"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(request))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("SOUMISE"));
		mockMvc.perform(get(requestsPath)
				.with(httpBasic("aminata.student", "Etudiant-reinitialise-2026!")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].subject").value("Attestation de scolarité"))
				.andExpect(jsonPath("$[0].reference").value(org.hamcrest.Matchers.startsWith("DEM-")));
		mockMvc.perform(post("/api/admin/student-accounts")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"studentId":"00000000-0000-0000-0000-000000000070",
					 "login":"aminata.duplicate","email":"another.student@example.test",
					 "initialPassword":"Etudiant-test-2026!"}
					"""))
				.andExpect(status().isConflict());
	}

	@Test
	@Transactional
	void studentPortalShowsPublishedAnnouncementsConfirmedSessionsAndOwnNotifications() throws Exception {
		String studentLogin = "announcement.student";
		String password = "Announcement-test-2026!";
		UUID studentId = UUID.randomUUID();
		String studentToken = studentId.toString().substring(0, 8);
		jdbc.update("""
			insert into etudiant (id, matricule, nom, prenoms, email, statut)
			values (?, ?, 'Test', 'Annonce', ?, 'ACTIF')
			""", studentId, "ENI-TEST-" + studentToken, "annonce-" + studentToken + "@example.test");
		jdbc.update("""
			insert into inscription_pedagogique
			  (id, etudiant_id, promotion_id, programme_id, date_inscription, statut, numero_inscription)
			values (?, ?, '00000000-0000-0000-0000-000000000041',
			        '00000000-0000-0000-0000-000000000050', current_date, 'VALIDEE', ?)
			""", UUID.randomUUID(), studentId, "INS-TEST-" + studentToken);
		mockMvc.perform(post("/api/admin/student-accounts")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"studentId":"%s",
					 "login":"announcement.student","email":"announcement.student@example.test",
					 "initialPassword":"Announcement-test-2026!"}
					""".formatted(studentId)))
				.andExpect(status().isCreated());

		String createAnnouncement = """
			{"title":"Information de rentrée","content":"Consultez les horaires publiés.",
			 "startsAt":"2000-01-01T00:00:00Z","endsAt":null}
			""";
		String announcementJson = mockMvc.perform(post("/api/admin/annonces")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(createAnnouncement))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("BROUILLON"))
				.andReturn().getResponse().getContentAsString();
		String announcementId = objectMapper.readTree(announcementJson).get("id").asText();
		mockMvc.perform(put("/api/admin/annonces/" + announcementId + "/publication")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLIEE"));

		String studentBase = "/api/etudiants/me";
		mockMvc.perform(get(studentBase + "/annonces").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].titre").value("Information de rentrée"));
		String notificationsJson = mockMvc.perform(get(studentBase + "/notifications")
				.with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].titre_annonce").value("Information de rentrée"))
				.andReturn().getResponse().getContentAsString();
		String notificationId = objectMapper.readTree(notificationsJson).get(0).get("id").asText();
		mockMvc.perform(put(studentBase + "/notifications/" + notificationId + "/lecture")
				.with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("LUE"));
		mockMvc.perform(put("/api/admin/annonces/" + announcementId + "/cloture")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOTUREE"));
		mockMvc.perform(get(studentBase + "/annonces").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());

		UUID sessionId = jdbc.queryForObject("""
			select id from seance_cours
			where promotion_id = '00000000-0000-0000-0000-000000000041'
			limit 1
			""", UUID.class);
		jdbc.update("update seance_cours set date_seance = current_date + 7, statut = 'CONFIRMEE' where id = ?", sessionId);
		mockMvc.perform(get(studentBase + "/emploi-du-temps").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(sessionId.toString()));
		jdbc.update("update seance_cours set statut = 'PLANIFIEE' where id = ?", sessionId);
		mockMvc.perform(get(studentBase + "/emploi-du-temps").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());
	}

	@Test
	@Transactional
	void studentAndDepartmentCanExchangeRequestMessagesAndSafeAttachments() throws Exception {
		String studentLogin = "request.thread.student";
		String password = "Request-thread-2026!";
		UUID studentId = UUID.randomUUID();
		String studentToken = studentId.toString().substring(0, 8);
		jdbc.update("""
			insert into etudiant (id, matricule, nom, prenoms, email, statut)
			values (?, ?, 'Test', 'Demande', ?, 'ACTIF')
			""", studentId, "ENI-THREAD-" + studentToken, "thread-" + studentToken + "@example.test");
		jdbc.update("""
			insert into inscription_pedagogique
			  (id, etudiant_id, promotion_id, programme_id, date_inscription, statut, numero_inscription)
			values (?, ?, '00000000-0000-0000-0000-000000000041',
			        '00000000-0000-0000-0000-000000000050', current_date, 'VALIDEE', ?)
			""", UUID.randomUUID(), studentId, "INS-THREAD-" + studentToken);
		mockMvc.perform(post("/api/admin/student-accounts")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"studentId":"%s",
					 "login":"request.thread.student","email":"request.thread@example.test",
					 "initialPassword":"Request-thread-2026!"}
					""".formatted(studentId)))
				.andExpect(status().isCreated());

		UUID requestTypeId = jdbc.queryForObject(
				"select id from type_demande where code = 'ATTESTATION_SCOLARITE'", UUID.class);
		String requestJson = mockMvc.perform(post("/api/etudiants/me/demandes")
				.with(httpBasic(studentLogin, password))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"typeId":"%s","subject":"Attestation pour échange",
					 "description":"Demande de justificatif.","departmentId":"00000000-0000-0000-0000-000000000010",
					 "academicYearId":"00000000-0000-0000-0000-000000000020"}
					""".formatted(requestTypeId)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String requestId = objectMapper.readTree(requestJson).get("id").asText();
		String studentBase = "/api/etudiants/me/demandes/" + requestId;
		String departmentBase = "/api/departements/00000000-0000-0000-0000-000000000010/demandes/" + requestId;
		mockMvc.perform(get(studentBase + "/historique").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].nouveau_statut").value("SOUMISE"));

		mockMvc.perform(post(studentBase + "/messages")
				.with(httpBasic(studentLogin, password))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"content\":\"Je joins le justificatif demandé.\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ENVOYE"));
		mockMvc.perform(post(departmentBase + "/messages")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"content\":\"Merci de fournir une copie lisible.\",\"type\":\"DEMANDE_COMPLEMENT\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(get(studentBase + "/messages").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[1].type_echange").value("DEMANDE_COMPLEMENT"));

		MockMultipartFile file = new MockMultipartFile(
				"file", "justificatif.pdf", "application/pdf", "%PDF-1.4 contenu de test".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		String attachmentJson = mockMvc.perform(multipart(studentBase + "/pieces")
				.file(file)
				.param("comment", "Document justificatif")
				.with(httpBasic(studentLogin, password)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("AJOUTEE"))
				.andReturn().getResponse().getContentAsString();
		String attachmentId = objectMapper.readTree(attachmentJson).get("id").asText();
		mockMvc.perform(get(studentBase + "/pieces").with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].nom_original").value("justificatif.pdf"));
		mockMvc.perform(multipart(studentBase + "/pieces")
				.file(new MockMultipartFile("file", "fake.pdf", "application/pdf", "not a PDF".getBytes()))
				.with(httpBasic(studentLogin, password)))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get(departmentBase + "/pieces/" + attachmentId)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
						.bytes("%PDF-1.4 contenu de test".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
		mockMvc.perform(get("/api/etudiants/me/notifications")
				.with(httpBasic(studentLogin, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].demande_id").value(requestId));
	}

	@Test
	void departmentHeadAccountIsNominationBoundAndScopedToItsDepartment() throws Exception {
		jdbc.update("""
			insert into departement (id, etablissement_id, code, libelle)
			values ('00000000-0000-0000-0000-000000000011',
			        '00000000-0000-0000-0000-000000000001', 'AUTRE', 'Autre département')
			""");
		mockMvc.perform(get("/api/admin/department-head-accounts/options")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.teachers[0].code").value("ENS-001"))
				.andExpect(jsonPath("$.departments[0].id").exists());
		mockMvc.perform(post("/api/admin/department-head-accounts")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"teacherId":"00000000-0000-0000-0000-000000000080",
					 "departmentId":"00000000-0000-0000-0000-000000000010",
					 "login":"moussa.chef","email":"moussa.chef@example.test",
					 "initialPassword":"Chef-dept-test-2026!",
					 "validFrom":"2026-12-01","appointmentReference":"NOM-INFO-2026-001"}
					"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.login").value("moussa.chef"))
				.andExpect(jsonPath("$.department.code").value("INFO"))
				.andExpect(jsonPath("$.status").value("ACTIF"));
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/overview")
				.with(httpBasic("moussa.chef", "Chef-dept-test-2026!")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.roleLabel").value("Chef de département"));
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/workflows/references")
				.with(httpBasic("moussa.chef", "Chef-dept-test-2026!")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000011/overview")
				.with(httpBasic("moussa.chef", "Chef-dept-test-2026!")))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/resources")
				.with(httpBasic("moussa.chef", "Chef-dept-test-2026!")))
				.andExpect(status().isForbidden());
	}

	@Test
	void administratorCanCreateDepartmentGradeCampaign() throws Exception {
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/campagnes")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"label":"Campagne de test","academicYearId":"00000000-0000-0000-0000-000000000020","opensAt":"2027-01-05T08:00:00Z","closesAt":"2027-01-20T18:00:00Z"}
					"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PLANIFIEE"));
	}

	@Test
	void administratorCanReadPlanningReferencesAndDepartmentRequests() throws Exception {
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/planification/options")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rooms[0].code").value("A-101"))
				.andExpect(jsonPath("$.timeSlots").isArray());
		mockMvc.perform(get("/api/departements/00000000-0000-0000-0000-000000000010/demandes")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk());
	}

	@Test
	void planningRejectsOverlappingRoomTeacherOrPromotionSessions() throws Exception {
		String session = """
			{"academicYearId":"00000000-0000-0000-0000-000000000020",
			 "promotionId":"00000000-0000-0000-0000-000000000041",
			 "teacherId":"00000000-0000-0000-0000-000000000080",
			 "courseUnitId":"00000000-0000-0000-0000-000000000063",
			 "roomId":"00000000-0000-0000-0000-000000000091",
			 "timeSlotId":"00000000-0000-0000-0000-000000000092",
			 "date":"2026-12-14","sessionType":"COURS"}
			""";
		String sessionResponse = mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/seances")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PLANIFIEE"))
				.andReturn().getResponse().getContentAsString();
		String sessionId = objectMapper.readTree(sessionResponse).get("id").asText();
		mockMvc.perform(put("/api/departements/00000000-0000-0000-0000-000000000010/seances/"
				+ sessionId + "/publication")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"PUBLIEE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLIEE"));
		mockMvc.perform(post("/api/departements/00000000-0000-0000-0000-000000000010/seances")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(session))
				.andExpect(status().isConflict());
	}

	@Test
	void gradeImportIsStoredPendingAndCanBeAcademicallyValidated() throws Exception {
		String base = "/api/departements/00000000-0000-0000-0000-000000000010";
		jdbc.update("""
			insert into inscription_ec (id, inscription_id, ue_element_id, statut, origine)
			values ('00000000-0000-0000-0000-000000000072',
			        '00000000-0000-0000-0000-000000000071',
			        '00000000-0000-0000-0000-000000000063', 'INSCRITE', 'OBLIGATOIRE')
			on conflict (inscription_id, ue_element_id) do nothing
			""");
		String campaignResponse = mockMvc.perform(post(base + "/campagnes")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"label":"Import de test","academicYearId":"00000000-0000-0000-0000-000000000020",
					 "opensAt":"2026-10-01T00:00:00Z","closesAt":"2027-02-15T00:00:00Z"}
					"""))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String campaignId = objectMapper.readTree(campaignResponse).get("id").asText();
		UUID evaluationTypeId = jdbc.queryForObject(
				"select id from type_evaluation where code = 'CONTROLE_CONTINU'", UUID.class);
		String evaluationResponse = mockMvc.perform(post(base + "/evaluations")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"assignmentId":"00000000-0000-0000-0000-000000000093",
					 "typeId":"%s","title":"Contrôle de test","date":"2026-12-15T10:00:00Z",
					 "scale":20,"session":"NORMALE"}
					""".formatted(evaluationTypeId)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		String evaluationId = objectMapper.readTree(evaluationResponse).get("id").asText();
		mockMvc.perform(put(base + "/campagnes/" + campaignId + "/statut")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"OUVERTE\"}"))
				.andExpect(status().isOk());

		var firstFile = new MockMultipartFile("file", "notes.csv", "text/csv",
				"matricule,note\nENI-2026-001,16\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		String firstImportResponse = mockMvc.perform(multipart(base + "/evaluations/" + evaluationId + "/import")
				.file(firstFile)
				.param("campaignId", campaignId)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SOUMISE"))
				.andExpect(jsonPath("$.validLines").value(1))
				.andExpect(jsonPath("$.rejectedLines").value(0))
				.andReturn().getResponse().getContentAsString();
		String firstImportId = objectMapper.readTree(firstImportResponse).get("importId").asText();
		mockMvc.perform(put(base + "/soumissions/" + firstImportId + "/decision")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"REJETER\",\"comment\":\"Correction demandée\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJETEE"));
		var correctedFile = new MockMultipartFile("file", "notes-corrigees.csv", "text/csv",
				"matricule,note\nENI-2026-001,17\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		String correctedImportResponse = mockMvc.perform(multipart(base + "/evaluations/" + evaluationId + "/import")
				.file(correctedFile)
				.param("campaignId", campaignId)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SOUMISE"))
				.andReturn().getResponse().getContentAsString();
		String correctedImportId = objectMapper.readTree(correctedImportResponse).get("importId").asText();
		mockMvc.perform(put(base + "/soumissions/" + correctedImportId + "/decision")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"VALIDER\",\"comment\":\"Vérification terminée\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("VALIDEE"));
		org.junit.jupiter.api.Assertions.assertEquals(1,
				jdbc.queryForObject("select count(*) from revision_note", Integer.class));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("17.00"),
				jdbc.queryForObject("select valeur from note where evaluation_id = ?",
						java.math.BigDecimal.class, UUID.fromString(evaluationId)));
	}

	@Test
	@Transactional
	void gradeDeliberationUsesConfirmedFormulaCoefficientsCreditsAndPublicationGate() throws Exception {
		UUID studentId = UUID.randomUUID();
		UUID studentEnrollmentId = UUID.randomUUID();
		UUID ueId = UUID.randomUUID();
		UUID ecId = UUID.randomUUID();
		UUID programmeUeId = UUID.randomUUID();
		UUID ueElementId = UUID.randomUUID();
		UUID assignmentId = UUID.randomUUID();
		String suffix = studentId.toString().substring(0, 8);
		String login = "results-" + studentId.toString().substring(0, 8);
		jdbc.update("""
			insert into etudiant (id, matricule, nom, prenoms, statut)
			values (?, ?, 'Test', 'Résultats', 'ACTIF')
			""", studentId, "RES-" + suffix);
		jdbc.update("""
			insert into unite_enseignement (id, code_ue, intitule, credits_prevus, semestre_id)
			values (?, ?, 'UE test règles', 5, '00000000-0000-0000-0000-000000000021')
			""", ueId, "UE-" + suffix);
		jdbc.update("""
			insert into element_constitutif
			  (id, code_ec, intitule, volume_tp, credits_prevus)
			values (?, ?, 'Module test règles', 10, 5)
			""", ecId, "EC-" + suffix);
		jdbc.update("""
			insert into programme_ue (id, programme_id, ue_id, ordre, credits_programme)
			values (?, '00000000-0000-0000-0000-000000000050', ?, 1, 5)
			""", programmeUeId, ueId);
		jdbc.update("""
			insert into ue_element (id, programme_ue_id, ec_id, ordre, credits_ec_dans_ue)
			values (?, ?, ?, 1, 5)
			""", ueElementId, programmeUeId, ecId);
		jdbc.update("""
			insert into affectation_enseignement
			  (id, enseignant_id, ue_element_id, date_debut, role_enseignement, statut)
			values (?, '00000000-0000-0000-0000-000000000080', ?, '2026-10-01', 'TITULAIRE', 'ACTIVE')
			""", assignmentId, ueElementId);
		jdbc.update("""
			insert into inscription_pedagogique
			  (id, etudiant_id, promotion_id, programme_id, date_inscription, statut, numero_inscription)
			values (?, ?, '00000000-0000-0000-0000-000000000041',
			        '00000000-0000-0000-0000-000000000050', current_date, 'VALIDEE', ?)
			""", studentEnrollmentId, studentId, "RES-" + suffix);
		UUID enrollmentCourseId = UUID.randomUUID();
		jdbc.update("""
			insert into inscription_ec (id, inscription_id, ue_element_id, statut, origine)
			values (?, ?,
			        ?, 'INSCRITE', 'OBLIGATOIRE')
			""", enrollmentCourseId, studentEnrollmentId, ueElementId);
		jdbc.update("update ue_element set coefficient = 2 where id = ?", ueElementId);
		UUID secondSemesterId = UUID.randomUUID();
		jdbc.update("""
			insert into semestre (id, annee_id, code, libelle, date_debut, date_fin, ordre)
			values (?, '00000000-0000-0000-0000-000000000020', 'S2', 'Semestre 2 test',
			        '2027-02-16', '2027-07-31', 2)
			""", secondSemesterId);
		String department = "/api/departements/00000000-0000-0000-0000-000000000010";
		mockMvc.perform(put(department + "/annees/00000000-0000-0000-0000-000000000020/rattrapage")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"dateSession\":\"2027-07-30T10:00:00Z\"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(put(department + "/annees/00000000-0000-0000-0000-000000000020/rattrapage")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"dateSession\":\"2027-08-15T10:00:00Z\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROGRAMMEE"));

		UUID practicalType = jdbc.queryForObject(
				"select id from type_evaluation where code = 'TRAVAUX_PRATIQUES'", UUID.class);
		UUID courseworkType = jdbc.queryForObject(
				"select id from type_evaluation where code = 'CONTROLE_CONTINU'", UUID.class);
		UUID examType = jdbc.queryForObject(
				"select id from type_evaluation where code = 'EXAMEN'", UUID.class);
		UUID practical = UUID.randomUUID();
		UUID coursework = UUID.randomUUID();
		UUID secondCoursework = UUID.randomUUID();
		UUID exam = UUID.randomUUID();
		insertValidatedGrade(practical, assignmentId, practicalType, enrollmentCourseId, "TP", "NORMALE", "14");
		insertValidatedGrade(coursework, assignmentId, courseworkType, enrollmentCourseId, "Devoir", "NORMALE", "16");
		insertValidatedGrade(secondCoursework, assignmentId, courseworkType, enrollmentCourseId, "Devoir 2", "NORMALE", "12");
		insertValidatedGrade(exam, assignmentId, examType, enrollmentCourseId, "Examen", "NORMALE", "10");

		mockMvc.perform(post(department + "/evaluations")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"assignmentId\":\"" + assignmentId + "\",\"typeId\":\"" + examType
						+ "\",\"title\":\"Rattrapage hors calendrier\",\"date\":\"2027-08-14T10:00:00Z\",\"scale\":20,\"session\":\"RATTRAPAGE\"}"))
				.andExpect(status().isConflict());
		mockMvc.perform(post(department + "/evaluations")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"assignmentId\":\"" + assignmentId + "\",\"typeId\":\"" + courseworkType
						+ "\",\"title\":\"Rattrapage non examen\",\"date\":\"2027-08-15T10:00:00Z\",\"scale\":20,\"session\":\"RATTRAPAGE\"}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post(department + "/evaluations")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"assignmentId\":\"" + assignmentId + "\",\"typeId\":\"" + examType
						+ "\",\"title\":\"Rattrapage\",\"date\":\"2027-08-15T10:00:00Z\",\"scale\":20,\"session\":\"RATTRAPAGE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("BROUILLON"));
		String deliberationJson = mockMvc.perform(post(department + "/semestres/00000000-0000-0000-0000-000000000021/deliberations")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"appealDeadline\":\"2027-01-30T00:00:00Z\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PREPAREE"))
				.andReturn().getResponse().getContentAsString();
		UUID deliberationId = UUID.fromString(objectMapper.readTree(deliberationJson).get("id").asText());
		UUID resultId = jdbc.queryForObject(
				"select id from resultat_ec where deliberation_id = ?", UUID.class, deliberationId);
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("14.00"),
				jdbc.queryForObject("select mcc from resultat_ec where id = ?", java.math.BigDecimal.class, resultId));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("11.33"),
				jdbc.queryForObject("select moyenne from resultat_ec where id = ?", java.math.BigDecimal.class, resultId));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("5.00"),
				jdbc.queryForObject("select credits_obtenus from resultat_ec where id = ?", java.math.BigDecimal.class, resultId));
		UUID studentAccountId = UUID.randomUUID();
		jdbc.update("""
			insert into utilisateur (id, etudiant_id, login, email, mot_de_passe_hash, statut)
			values (?, ?, ?, ?, '{noop}test-password', 'ACTIF')
			""", studentAccountId, studentId, login, login + "@example.test");
		jdbc.update("""
			insert into utilisateur_role (utilisateur_id, role_id, date_debut)
			select ?, id, current_date from role where code = 'ETUDIANT'
			""", studentAccountId);
		mockMvc.perform(get("/api/etudiants/me/resultats").with(httpBasic(login, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());
		mockMvc.perform(put(department + "/deliberations/" + deliberationId + "/publication")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLIEE"));
		mockMvc.perform(get("/api/etudiants/me/resultats").with(httpBasic(login, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].mcc").value(14.00))
				.andExpect(jsonPath("$[0].moyenne").value(11.33));

		var pdf = new MockMultipartFile("file", "preuve.pdf", "application/pdf",
				"%PDF-1.7\npreuve\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
		String appealJson = mockMvc.perform(multipart("/api/etudiants/me/resultats/" + resultId + "/reclamations")
				.file(pdf)
				.param("reason", "Je demande la vérification de ma note.")
				.with(httpBasic(login, "test-password")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("SOUMISE"))
				.andReturn().getResponse().getContentAsString();
		UUID appealId = UUID.fromString(objectMapper.readTree(appealJson).get("id").asText());
		mockMvc.perform(get(department + "/reclamations").with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(appealId.toString()))
				.andExpect(jsonPath("$[0].pieces").value(1));
		UUID pieceId = jdbc.queryForObject(
				"select id from reclamation_piece where reclamation_id = ?", UUID.class, appealId);
		mockMvc.perform(get(department + "/reclamations/" + appealId + "/pieces/" + pieceId)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(result -> org.junit.jupiter.api.Assertions.assertArrayEquals(
						"%PDF-1.7\npreuve\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII),
						result.getResponse().getContentAsByteArray()));
		UUID courseworkNoteId = jdbc.queryForObject(
				"select id from note where evaluation_id = ?", UUID.class, coursework);
		mockMvc.perform(get(department + "/reclamations/" + appealId + "/evaluations")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.note_id == '" + courseworkNoteId + "')]").exists());
		mockMvc.perform(put(department + "/reclamations/" + appealId + "/decision")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"ACCEPTER\",\"comment\":\"Erreur de saisie confirmée.\",\"noteId\":\""
						+ courseworkNoteId + "\",\"correctedValue\":18}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACCEPTEE"))
				.andExpect(jsonPath("$.correctedFinalGrade").value(11.53));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("18.00"),
				jdbc.queryForObject("select valeur from note where id = ?", java.math.BigDecimal.class, courseworkNoteId));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("14.60"),
				jdbc.queryForObject("select mcc from resultat_ec where id = ?", java.math.BigDecimal.class, resultId));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("11.53"),
				jdbc.queryForObject("select moyenne from resultat_ec where id = ?", java.math.BigDecimal.class, resultId));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("11.53"),
				jdbc.queryForObject("select moyenne_semestre from resultat_semestre where deliberation_id = ?",
						java.math.BigDecimal.class, deliberationId));
		org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("11.53"),
				jdbc.queryForObject("select moyenne_ue from resultat_ue where deliberation_id = ?",
						java.math.BigDecimal.class, deliberationId));
		org.junit.jupiter.api.Assertions.assertEquals("2",
				jdbc.queryForObject("select version_resultat from resultat_ec where id = ?", String.class, resultId));
		org.junit.jupiter.api.Assertions.assertEquals(1,
				jdbc.queryForObject("select count(*) from correction_reclamation_note where reclamation_id = ?",
						Integer.class, appealId));
		mockMvc.perform(get("/api/etudiants/me/resultats").with(httpBasic(login, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].mcc").value(14.60))
				.andExpect(jsonPath("$[0].moyenne").value(11.53));
		mockMvc.perform(get("/api/etudiants/me/resultats/reclamations").with(httpBasic(login, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].statut").value("ACCEPTEE"))
				.andExpect(jsonPath("$[0].commentaire_decision").value("Erreur de saisie confirmée."));
	}

	@Test
	void establishmentIdentityIsEniAbtBamako() {
		String nom = jdbc.queryForObject(
				"select nom from etablissement where code = 'ENI-ABT'",
				String.class);
		org.junit.jupiter.api.Assertions.assertEquals(
				"École Nationale d'Ingénieurs Abderhamane Baba Touré",
				nom);
		org.junit.jupiter.api.Assertions.assertFalse(nom.toLowerCase().contains("abidjan"));
		org.junit.jupiter.api.Assertions.assertFalse(nom.toLowerCase().contains("bingerville"));
	}

	@Test
	void journalAuditIsImmutableInDatabaseAndReadOnlyInAdminApi() throws Exception {
		UUID auditId = UUID.randomUUID();
		jdbc.update("""
			insert into journal_audit (id, action, objet_type, objet_id, motif)
			values (?, 'TEST_INSERT', 'TEST', ?, 'test immutabilite')
			""", auditId, UUID.randomUUID());

		mockMvc.perform(put("/api/admin/journal_audit/" + auditId)
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"motif\":\"tampered\"}"))
				.andExpect(status().isConflict());
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/admin/journal_audit/" + auditId)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isConflict());

		org.junit.jupiter.api.Assertions.assertThrows(
				org.springframework.dao.DataAccessException.class,
				() -> jdbc.update("update journal_audit set motif = 'tampered' where id = ?", auditId));
		org.junit.jupiter.api.Assertions.assertThrows(
				org.springframework.dao.DataAccessException.class,
				() -> jdbc.update("delete from journal_audit where id = ?", auditId));
	}

	@Test
	void contextualUniquenessAllowsSameOfficialUeAndEcCodesAcrossDifferentProgrammes() {
		UUID progA = UUID.randomUUID();
		UUID progB = UUID.randomUUID();
		String suffix = progA.toString().substring(0, 6);
		jdbc.update("""
			insert into programme_pedagogique (id, filiere_id, classe_id, code, version, date_effet_debut, statut)
			values (?, '00000000-0000-0000-0000-000000000030', '00000000-0000-0000-0000-000000000040', ?, '1.0', '2026-10-01', 'BROUILLON')
			""", progA, "PRG-A-" + suffix);
		jdbc.update("""
			insert into programme_pedagogique (id, filiere_id, classe_id, code, version, date_effet_debut, statut)
			values (?, '00000000-0000-0000-0000-000000000030', '00000000-0000-0000-0000-000000000040', ?, '1.0', '2026-10-01', 'BROUILLON')
			""", progB, "PRG-B-" + suffix);

		jdbc.update("insert into unite_enseignement (id, programme_id, code_ue, intitule, credits_prevus) values (?, ?, 'INF1521', 'UE Parcours A', 4)",
				UUID.randomUUID(), progA);
		jdbc.update("insert into unite_enseignement (id, programme_id, code_ue, intitule, credits_prevus) values (?, ?, 'INF1521', 'UE Parcours B', 6)",
				UUID.randomUUID(), progB);
		org.junit.jupiter.api.Assertions.assertThrows(
				org.springframework.dao.DuplicateKeyException.class,
				() -> jdbc.update("insert into unite_enseignement (id, programme_id, code_ue, intitule, credits_prevus) values (?, ?, 'INF1521', 'Doublon A', 4)",
						UUID.randomUUID(), progA));

		jdbc.update("insert into element_constitutif (id, programme_id, code_ec, intitule, credits_prevus) values (?, ?, 'TCC2321', 'EC Parcours A', 2)",
				UUID.randomUUID(), progA);
		jdbc.update("insert into element_constitutif (id, programme_id, code_ec, intitule, credits_prevus) values (?, ?, 'TCC2321', 'EC Parcours B', 3)",
				UUID.randomUUID(), progB);
		org.junit.jupiter.api.Assertions.assertThrows(
				org.springframework.dao.DuplicateKeyException.class,
				() -> jdbc.update("insert into element_constitutif (id, programme_id, code_ec, intitule, credits_prevus) values (?, ?, 'TCC2321', 'Doublon EC A', 2)",
						UUID.randomUUID(), progA));
	}

	@Test
	void pilotageAndStudentAcademicProfileEndpointsEnforceScopeAndReturnRealData() throws Exception {
		String deptId = "00000000-0000-0000-0000-000000000010";
		mockMvc.perform(get("/api/departements/" + deptId + "/pilotage/effectifs")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalActifs").isNumber())
				.andExpect(jsonPath("$.parFiliere").isArray())
				.andExpect(jsonPath("$.parClasse").isArray());

		mockMvc.perform(get("/api/departements/" + deptId + "/pilotage/etudiants?page=0&size=10")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isArray())
				.andExpect(jsonPath("$.total").isNumber());

		mockMvc.perform(get("/api/departements/" + deptId + "/pilotage/progression-notes?page=0&size=10")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isArray());

		// Un étudiant ne peut pas accéder au pilotage départemental
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		UUID studentId = UUID.randomUUID();
		UUID userId = UUID.randomUUID();
		String stuLogin = "pa03stu-" + suffix;
		jdbc.update("insert into etudiant (id, matricule, nom, prenoms, statut) values (?, ?, 'Pa03', 'Student', 'ACTIF')",
				studentId, "PA03-" + suffix);
		jdbc.update("insert into utilisateur (id, etudiant_id, login, email, mot_de_passe_hash, statut) values (?, ?, ?, ?, '{noop}test-password', 'ACTIF')",
				userId, studentId, stuLogin, stuLogin + "@example.test");
		jdbc.update("insert into utilisateur_role (utilisateur_id, role_id, date_debut) select ?, id, current_date from role where code = 'ETUDIANT'",
				userId);

		mockMvc.perform(get("/api/departements/" + deptId + "/pilotage/effectifs")
				.with(httpBasic(stuLogin, "test-password")))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/etudiants/me/profil")
				.with(httpBasic(stuLogin, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.student.matricule").value("PA03-" + suffix));
		mockMvc.perform(get("/api/etudiants/me/inscriptions")
				.with(httpBasic(stuLogin, "test-password")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/etudiants/me/absences")
				.with(httpBasic(stuLogin, "test-password")))
				.andExpect(status().isOk());
	}

	@Test
	void teacherRosterTemplateAndControlledCsvImportEnforceSecurityAndValidation() throws Exception {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		UUID teacherId = UUID.randomUUID();
		UUID teacherUserId = UUID.randomUUID();
		String teacherLogin = "pa04ens-" + suffix;
		jdbc.update("insert into enseignant (id, matricule_enseignant, nom, prenoms, statut) values (?, ?, 'Pa04', 'Teacher', 'ACTIF')",
				teacherId, "ENS-PA04-" + suffix);
		jdbc.update("insert into utilisateur (id, enseignant_id, login, email, mot_de_passe_hash, statut) values (?, ?, ?, ?, '{noop}test-password', 'ACTIF')",
				teacherUserId, teacherId, teacherLogin, teacherLogin + "@example.test");
		jdbc.update("insert into utilisateur_role (utilisateur_id, role_id, date_debut) select ?, id, current_date from role where code = 'ENSEIGNANT'",
				teacherUserId);

		UUID ueElementId = jdbc.queryForObject("select id from ue_element limit 1", UUID.class);

		// Enseignant non affecté à ueElementId -> 404
		mockMvc.perform(get("/api/enseignants/me/cours/" + ueElementId + "/inscrits")
				.with(httpBasic(teacherLogin, "test-password")))
				.andExpect(status().isNotFound());

		// Créer affectation, campagne ouverte, évaluation et étudiant inscrit
		UUID assignmentId = UUID.randomUUID();
		UUID campaignId = UUID.randomUUID();
		UUID evalId = UUID.randomUUID();
		UUID stuId = UUID.randomUUID();
		UUID inscId = UUID.randomUUID();
		UUID inscEcId = UUID.randomUUID();
		String mat = "PA04STU-" + suffix;
		jdbc.update("insert into affectation_enseignement (id, enseignant_id, ue_element_id, date_debut, role_enseignement, statut) values (?, ?, ?, current_date, 'TITULAIRE', 'ACTIVE')",
				assignmentId, teacherId, ueElementId);
		jdbc.update("insert into campagne_saisie (id, libelle, annee_id, date_ouverture, date_fermeture, perimetre_json, statut) values (?, ?, '00000000-0000-0000-0000-000000000020', now() - interval '1 day', now() + interval '5 day', '{\"departmentId\":\"00000000-0000-0000-0000-000000000010\"}', 'OUVERTE')",
				campaignId, "Campagne PA04 " + suffix);
		jdbc.update("insert into evaluation (id, affectation_id, type_evaluation_id, libelle, date_evaluation, bareme, session, statut) values (?, ?, (select id from type_evaluation where code='DEVOIR' limit 1), 'Devoir PA04', now(), 20, 'NORMALE', 'BROUILLON')",
				evalId, assignmentId);
		jdbc.update("insert into etudiant (id, matricule, nom, prenoms, statut) values (?, ?, 'Diarra', 'Kadi', 'ACTIF')", stuId, mat);
		jdbc.update("insert into inscription_pedagogique (id, etudiant_id, promotion_id, programme_id, date_inscription, statut, numero_inscription) values (?, ?, '00000000-0000-0000-0000-000000000041', '00000000-0000-0000-0000-000000000050', current_date, 'VALIDEE', ?)",
				inscId, stuId, "INS-PA04-" + suffix);
		jdbc.update("insert into inscription_ec (id, inscription_id, ue_element_id, statut, origine) values (?, ?, ?, 'INSCRITE', 'OBLIGATOIRE')",
				inscEcId, inscId, ueElementId);

		mockMvc.perform(get("/api/enseignants/me/cours/" + ueElementId + "/inscrits")
				.with(httpBasic(teacherLogin, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].matricule").value(mat));

		mockMvc.perform(get("/api/enseignants/me/evaluations/" + evalId + "/modele")
				.with(httpBasic(teacherLogin, "test-password")))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
						.string(org.hamcrest.Matchers.containsString(mat)));

		// Prévisualisation avec erreurs bloquantes (hors barème, doublon, mauvais étudiant)
		String badCsv = "#ENI_ABT_MODELE_V1;evaluation_id=" + UUID.randomUUID() + "\n"
				+ "inscription_ec_id;matricule;nom;prenoms;note_sur_20;statut_absence;motif\n"
				+ inscEcId + ";" + mat + ";Diarra;Kadi;25;AUCUNE;\n"
				+ inscEcId + ";" + mat + ";Diarra;Kadi;14;AUCUNE;\n"
				+ ";INCONNU-999;X;Y;12;AUCUNE;\n";
		var badFile = new org.springframework.mock.web.MockMultipartFile("file", "notes.csv", "text/csv", badCsv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		mockMvc.perform(multipart("/api/enseignants/me/evaluations/" + evalId + "/import/preview")
				.file(badFile)
				.with(httpBasic(teacherLogin, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.blockingErrors.length()").value(4));

		mockMvc.perform(multipart("/api/enseignants/me/evaluations/" + evalId + "/import")
				.file(badFile)
				.with(httpBasic(teacherLogin, "test-password")))
				.andExpect(status().isBadRequest());

		// Import valide en brouillon + audit
		String goodCsv = "#ENI_ABT_MODELE_V1;evaluation_id=" + evalId + "\n"
				+ "inscription_ec_id;matricule;nom;prenoms;note_sur_20;statut_absence;motif\n"
				+ inscEcId + ";" + mat + ";Diarra;Kadi;15.50;AUCUNE;\n";
		var goodFile = new org.springframework.mock.web.MockMultipartFile("file", "notes.csv", "text/csv", goodCsv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		mockMvc.perform(multipart("/api/enseignants/me/evaluations/" + evalId + "/import")
				.file(goodFile)
				.with(httpBasic(teacherLogin, "test-password")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.saved").value(1))
				.andExpect(jsonPath("$.status").value("BROUILLON"));
	}

	@Test
	void iamAdminLifecycleAndSecurityControlsWork() throws Exception {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		String login = "iam-" + suffix;

		// 1. /api/auth/me retourne les rôles et permissions issus de V19
		mockMvc.perform(get("/api/auth/me").with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.login").value("admin"))
				.andExpect(jsonPath("$.roles[0]").value("ADMIN"))
				.andExpect(jsonPath("$.permissions").isNotEmpty());

		// 2. Création utilisateur, consultation, modification statut, attribution/retrait rôle
		var createResult = mockMvc.perform(post("/api/admin/iam/users")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"login":"%s","email":"%s@example.test","initialPassword":"IamSecure!1234","roleCode":"ENSEIGNANT"}
					""".formatted(login, login)))
				.andExpect(status().isCreated())
				.andReturn();
		String createdId = new com.fasterxml.jackson.databind.ObjectMapper()
				.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

		mockMvc.perform(get("/api/admin/iam/users?q=" + login).with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].login").value(login))
				.andExpect(jsonPath("$.items[0].mot_de_passe_hash").doesNotExist());

		mockMvc.perform(get("/api/admin/iam/users/" + createdId).with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.permissions").isNotEmpty());

		// Utilisateur ordinaire refusé sur /api/admin/iam/** (403)
		mockMvc.perform(get("/api/admin/iam/users").with(httpBasic(login, "IamSecure!1234")))
				.andExpect(status().isForbidden());

		// Suspension -> authentification refusée (401), puis réactivation -> 200
		mockMvc.perform(put("/api/admin/iam/users/" + createdId)
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"statut\":\"SUSPENDU\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.statut").value("SUSPENDU"));
		mockMvc.perform(get("/api/auth/me").with(httpBasic(login, "IamSecure!1234")))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/admin/iam/users/" + createdId)
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"statut\":\"ACTIF\"}"))
				.andExpect(status().isOk());

		// Attribution rôle puis retrait
		var roleRes = mockMvc.perform(post("/api/admin/iam/users/" + createdId + "/roles")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"roleCode\":\"RESPONSABLE_DEPARTEMENT\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String userRoleId = new com.fasterxml.jackson.databind.ObjectMapper()
				.readTree(roleRes.getResponse().getContentAsString()).get("id").asText();
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.delete("/api/admin/iam/users/" + createdId + "/roles/" + userRoleId)
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isNoContent());

		// 3. Réinitialisation par jeton à usage unique + rejet du rejeu (409)
		var resetRes = mockMvc.perform(post("/api/admin/iam/users/" + createdId + "/password-reset")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.externalNotificationSent").value(false))
				.andReturn();
		String resetToken = new com.fasterxml.jackson.databind.ObjectMapper()
				.readTree(resetRes.getResponse().getContentAsString()).get("resetToken").asText();

		mockMvc.perform(post("/api/auth/password-reset/confirm")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"token":"%s","newPassword":"NewStrong!Pass99"}
					""".formatted(resetToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PASSWORD_UPDATED"));

		// Rejeu du même jeton -> 409 Conflict
		mockMvc.perform(post("/api/auth/password-reset/confirm")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"token":"%s","newPassword":"Another!Pass99"}
					""".formatted(resetToken)))
				.andExpect(status().isConflict());

		// Connexion avec le nouveau mot de passe -> 200 et journal_audit consultable
		mockMvc.perform(get("/api/auth/me").with(httpBasic(login, "NewStrong!Pass99")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/admin/iam/audit-logs?action=PASSWORD_RESET_COMPLETED")
				.with(httpBasic("admin", "change-me")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isNotEmpty());
	}

	@Test
	void enrollmentStudentValidationRejectsInvalidBirthDateEmailAndPhone() throws Exception {
		UUID deptId = UUID.fromString("00000000-0000-0000-0000-000000000010");
		UUID promoId = UUID.fromString("00000000-0000-0000-0000-000000000041");
		UUID progId = UUID.fromString("00000000-0000-0000-0000-000000000050");
		String today = java.time.LocalDate.now().toString();

		// Date de naissance aujourd'hui -> 400
		mockMvc.perform(post("/api/departements/" + deptId + "/scolarite/inscriptions")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"nom":"Diabaté","prenoms":"Chaka","dateNaissance":"%s","promotionId":"%s","programId":"%s","enrolledAt":"2026-10-15"}
					""".formatted(today, promoId, progId)))
				.andExpect(status().isBadRequest());

		// Courriel invalide -> 400
		mockMvc.perform(post("/api/departements/" + deptId + "/scolarite/inscriptions")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"nom":"Diabaté","prenoms":"Chaka","dateNaissance":"2003-05-10","email":"invalide@x","promotionId":"%s","programId":"%s","enrolledAt":"2026-10-15"}
					""".formatted(promoId, progId)))
				.andExpect(status().isBadRequest());

		// Téléphone > 15 chiffres -> 400
		mockMvc.perform(post("/api/departements/" + deptId + "/scolarite/inscriptions")
				.with(httpBasic("admin", "change-me"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"nom":"Diabaté","prenoms":"Chaka","dateNaissance":"2003-05-10","telephone":"+2237777777777777","promotionId":"%s","programId":"%s","enrolledAt":"2026-10-15"}
					""".formatted(promoId, progId)))
				.andExpect(status().isBadRequest());
	}

	private void insertValidatedGrade(
			UUID evaluationId, UUID assignmentId, UUID typeId, UUID enrollmentCourseId,
			String label, String session, String value) {
		jdbc.update("""
			insert into evaluation
			  (id, affectation_id, type_evaluation_id, libelle, date_evaluation, bareme, session, statut)
			values (?, ?, ?, ?, now(), 20, ?, 'VALIDEE')
			""", evaluationId, assignmentId, typeId, label, session);
		jdbc.update("""
			insert into note
			  (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie)
			values (?, ?, ?, 'VALIDEE', 'TEST')
			""", enrollmentCourseId, evaluationId, new java.math.BigDecimal(value));
	}

}
