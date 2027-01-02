package ml.eniabt.si;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class StudentRecordImportControllerTests {

  @Autowired
  MockMvc mockMvc;

  @Autowired
  JdbcTemplate jdbc;

  private final ObjectMapper objectMapper = new ObjectMapper();

  private static RequestPostProcessor adminUser() {
    return user("admin").authorities(new SimpleGrantedAuthority("ADMIN"));
  }

  private static RequestPostProcessor studentUser() {
    return user("etud").authorities(new SimpleGrantedAuthority("ETUDIANT"));
  }

  @Test
  void adminCanDownloadTemplatesAndOthersAreForbidden() throws Exception {
    mockMvc.perform(get("/api/admin/students/import/template?format=xlsx").with(adminUser()))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Disposition",
            "attachment; filename=\"modele_dossiers_etudiants.xlsx\""));

    mockMvc.perform(get("/api/admin/students/import/template?format=csv").with(adminUser()))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Disposition",
            "attachment; filename=\"modele_dossiers_etudiants.csv\""));

    mockMvc.perform(get("/api/admin/students/import/template?format=csv").with(studentUser()))
        .andExpect(status().isForbidden());
  }

  @Test
  void previewDetectsMultipleErrorsPerRowAndExistingMatriculeAndBlocksCommit() throws Exception {
    String csv = """
        matricule;nom;prenoms;date_naissance;email;telephone
        ENI-2026-9901;Sangare;Bintou;2005-03-10;bintou.sangare@eni-abt.test;+223 70 11 22 33
        ENI-2026-001;Traore;Aminata;2004-01-01;aminata@eni-abt.test;+223 70 00 00 00
        ENI-2026-9902;A;B;2099-01-01;email-invalide;123
        """;
    MockMultipartFile file = new MockMultipartFile(
        "file", "etudiants.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

    mockMvc.perform(multipart("/api/admin/students/import/preview")
            .file(file)
            .param("createAccounts", "true")
            .with(adminUser()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalRows").value(3))
        .andExpect(jsonPath("$.validCount").value(1))
        .andExpect(jsonPath("$.existingCount").value(1))
        .andExpect(jsonPath("$.errorCount").value(1))
        .andExpect(jsonPath("$.rows[0].status").value("VALIDE"))
        .andExpect(jsonPath("$.rows[1].status").value("EXISTANT"))
        .andExpect(jsonPath("$.rows[2].status").value("ERREUR"))
        .andExpect(jsonPath("$.rows[2].errors", hasSize(5)))
        .andExpect(jsonPath("$.rows[2].errors", hasItem("Une adresse électronique valide est obligatoire.")));

    mockMvc.perform(multipart("/api/admin/students/import/commit")
            .file(file)
            .param("createAccounts", "true")
            .with(adminUser()))
        .andExpect(status().isBadRequest());
  }

  @Test
  @Transactional
  void commitExcelCreatesStudentRecordsAndFunctionalAccounts() throws Exception {
    byte[] xlsxBytes;
    try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = workbook.createSheet("Etudiants");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("matricule");
      header.createCell(1).setCellValue("nom");
      header.createCell(2).setCellValue("prenoms");
      header.createCell(3).setCellValue("date_naissance");
      header.createCell(4).setCellValue("email");
      header.createCell(5).setCellValue("telephone");

      Row r1 = sheet.createRow(1);
      r1.createCell(0).setCellValue("ENI-2026-9955");
      r1.createCell(1).setCellValue("Kone");
      r1.createCell(2).setCellValue("Oumar");
      r1.createCell(3).setCellValue("2003-11-20");
      r1.createCell(4).setCellValue("oumar.kone@eni-abt.test");
      r1.createCell(5).setCellValue("+223 76 55 44 33");

      workbook.write(out);
      xlsxBytes = out.toByteArray();
    }

    MockMultipartFile file = new MockMultipartFile(
        "file",
        "import_etudiants.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        xlsxBytes);

    MvcResult result = mockMvc.perform(multipart("/api/admin/students/import/commit")
            .file(file)
            .param("createAccounts", "true")
            .with(adminUser()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.createdStudents").value(1))
        .andExpect(jsonPath("$.createdAccounts").value(1))
        .andExpect(jsonPath("$.credentials", hasSize(1)))
        .andReturn();

    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    String login = body.get("credentials").get(0).get("login").asText();
    String password = body.get("credentials").get(0).get("initialPassword").asText();
    assertThat(password.length()).isGreaterThanOrEqualTo(12);

    String storedHash = jdbc.queryForObject(
        "select mot_de_passe_hash from utilisateur where login = ?", String.class, login);
    assertThat(storedHash).isNotEqualTo(password);

    mockMvc.perform(get("/api/auth/me").with(httpBasic(login, password)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.login").value(login));
  }
}
