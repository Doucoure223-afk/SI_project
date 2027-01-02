package ml.eniabt.si.admin;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentRecordImportService {
  private static final int MAX_ROWS = 1000;
  private static final int INITIAL_PASSWORD_LENGTH = 14;
  private static final String PASSWORD_ALPHABET =
      "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*";
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final List<String> TEMPLATE_HEADERS = List.of(
      "matricule", "nom", "prenoms", "date_naissance", "email", "telephone", "login");
  private static final DateTimeFormatter FR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;

  public StudentRecordImportService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
  }

  public byte[] generateCsvTemplate() {
    StringBuilder sb = new StringBuilder("\uFEFF");
    sb.append(String.join(";", TEMPLATE_HEADERS)).append('\n');
    sb.append("ENI-2026-0999;Diallo;Aminata;2004-05-14;aminata.diallo@eni-abt.test;+223 70 00 00 01;aminata.diallo\n");
    return sb.toString().getBytes(StandardCharsets.UTF_8);
  }

  public byte[] generateXlsxTemplate() {
    try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = workbook.createSheet("Dossiers_etudiants");

      CellStyle headerStyle = workbook.createCellStyle();
      Font headerFont = workbook.createFont();
      headerFont.setBold(true);
      headerFont.setColor(IndexedColors.WHITE.getIndex());
      headerStyle.setFont(headerFont);
      headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
      headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

      Row header = sheet.createRow(0);
      for (int i = 0; i < TEMPLATE_HEADERS.size(); i++) {
        Cell cell = header.createCell(i);
        cell.setCellValue(TEMPLATE_HEADERS.get(i));
        cell.setCellStyle(headerStyle);
      }

      Row example = sheet.createRow(1);
      example.createCell(0).setCellValue("ENI-2026-0999");
      example.createCell(1).setCellValue("Diallo");
      example.createCell(2).setCellValue("Aminata");
      example.createCell(3).setCellValue("2004-05-14");
      example.createCell(4).setCellValue("aminata.diallo@eni-abt.test");
      example.createCell(5).setCellValue("+223 70 00 00 01");
      example.createCell(6).setCellValue("aminata.diallo");

      for (int i = 0; i < TEMPLATE_HEADERS.size(); i++) {
        sheet.autoSizeColumn(i);
      }

      workbook.write(out);
      return out.toByteArray();
    } catch (IOException ex) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
          "Impossible de générer le modèle Excel.");
    }
  }

  public ImportPreviewResult preview(MultipartFile file, boolean createAccounts) {
    List<RawRow> rawRows = parseFile(file);
    return analyzeRows(rawRows, createAccounts);
  }

  @Transactional
  public ImportCommitResult commit(MultipartFile file, boolean createAccounts, String actorLogin) {
    List<RawRow> rawRows = parseFile(file);
    ImportPreviewResult preview = analyzeRows(rawRows, createAccounts);

    if (preview.errorCount() > 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "L’importation est bloquée : corrigez les " + preview.errorCount()
              + " ligne(s) en erreur avant de confirmer.");
    }
    if (preview.validCount() == 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Aucun nouveau dossier valide à importer.");
    }

    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, actorLogin);
    UUID studentRoleId = createAccounts
        ? jdbc.queryForObject("select id from role where code = 'ETUDIANT'", UUID.class)
        : null;

    int createdStudents = 0;
    int createdAccounts = 0;
    int skippedExisting = 0;
    List<CreatedAccountCredential> credentials = new ArrayList<>();

    for (ImportPreviewRow row : preview.rows()) {
      if ("EXISTANT".equals(row.status())) {
        skippedExisting++;
        continue;
      }
      if (!"VALIDE".equals(row.status())) {
        continue;
      }

      UUID studentId = UUID.randomUUID();
      LocalDate birthDate = row.dateNaissance() == null || row.dateNaissance().isBlank()
          ? null
          : LocalDate.parse(row.dateNaissance());

      jdbc.update("""
          insert into etudiant (id, matricule, nom, prenoms, date_naissance, email, telephone, statut)
          values (?, ?, ?, ?, ?, ?, ?, 'ACTIF')
          """,
          studentId, row.matricule(), row.nom(), row.prenoms(),
          birthDate, blankToNull(row.email()), blankToNull(row.telephone()));

      jdbc.update("""
          insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
          values (?, 'ADMIN_STUDENT_RECORD_CREATED', 'etudiant', ?, ?)
          """,
          actorId, studentId,
          "Import dossier étudiant : " + row.matricule() + " (" + row.nom() + " " + row.prenoms() + ")");
      createdStudents++;

      if (createAccounts) {
        String initialPassword = generateInitialPassword();
        UUID userId = UUID.randomUUID();
        jdbc.update("""
            insert into utilisateur (id, etudiant_id, login, email, mot_de_passe_hash, statut)
            values (?, ?, ?, ?, ?, 'ACTIF')
            """,
            userId, studentId, row.suggestedLogin(), row.email(), passwordEncoder.encode(initialPassword));
        jdbc.update("""
            insert into utilisateur_role (utilisateur_id, role_id, date_debut)
            values (?, ?, current_date)
            """,
            userId, studentRoleId);
        jdbc.update("""
            insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
            values (?, 'STUDENT_ACCOUNT_CREATED', 'utilisateur', ?, ?)
            """,
            actorId, userId, "Compte étudiant créé par import pour " + row.matricule());

        createdAccounts++;
        credentials.add(new CreatedAccountCredential(
            row.matricule(), row.nom(), row.prenoms(), row.suggestedLogin(), row.email(), initialPassword));
      }
    }

    return new ImportCommitResult(createdStudents, createdAccounts, skippedExisting, credentials);
  }

  private ImportPreviewResult analyzeRows(List<RawRow> rawRows, boolean createAccounts) {
    Map<String, String> existingByMatricule = loadExistingMatricules();
    Set<String> existingStudentEmails = loadLowerSet("select lower(email) from etudiant where email is not null");
    Set<String> existingUserEmails = loadLowerSet("select lower(email) from utilisateur where email is not null");
    Set<String> existingLogins = loadLowerSet("select lower(login) from utilisateur where login is not null");

    Set<String> seenMatricules = new HashSet<>();
    Set<String> seenEmails = new HashSet<>();
    Set<String> seenLogins = new HashSet<>(existingLogins);
    Set<String> reservedMatricules = new HashSet<>(existingByMatricule.keySet());

    List<ImportPreviewRow> evaluated = new ArrayList<>();
    int validCount = 0;
    int errorCount = 0;
    int existingCount = 0;

    for (RawRow raw : rawRows) {
      List<String> errors = new ArrayList<>();
      String rawMatricule = normalizeUpper(raw.values().get("matricule"));
      String nom = trim(raw.values().get("nom"));
      String prenoms = trim(raw.values().get("prenoms"));
      String rawBirthDate = trim(raw.values().get("date_naissance"));
      String rawEmail = trim(raw.values().get("email"));
      String telephone = trim(raw.values().get("telephone"));
      String rawLogin = trim(raw.values().get("login"));

      if (nom.length() < 2 || nom.length() > 100) {
        errors.add("Le nom doit comporter entre 2 et 100 caractères.");
      }
      if (prenoms.length() < 2 || prenoms.length() > 150) {
        errors.add("Les prénoms doivent comporter entre 2 et 150 caractères.");
      }

      LocalDate parsedBirthDate = null;
      if (!rawBirthDate.isEmpty()) {
        parsedBirthDate = parseDate(rawBirthDate);
        if (parsedBirthDate == null
            || !parsedBirthDate.isBefore(LocalDate.now())
            || parsedBirthDate.getYear() < 1900) {
          errors.add("Date de naissance invalide (format attendu AAAA-MM-JJ ou JJ/MM/AAAA, antérieure à aujourd’hui).");
        }
      }

      String normalizedEmail = null;
      if (!rawEmail.isEmpty()) {
        try {
          normalizedEmail = AccountProvisioningPolicy.email(rawEmail);
          if (!seenEmails.add(normalizedEmail)) {
            errors.add("Adresse électronique en doublon dans le fichier : " + normalizedEmail + ".");
          } else if (existingStudentEmails.contains(normalizedEmail)
              || (createAccounts && existingUserEmails.contains(normalizedEmail))) {
            errors.add("Adresse électronique déjà utilisée en base : " + normalizedEmail + ".");
          }
        } catch (ResponseStatusException ex) {
          errors.add(ex.getReason());
        }
      } else if (createAccounts) {
        errors.add("L’adresse électronique est obligatoire pour créer un compte étudiant.");
      }

      if (!telephone.isEmpty()) {
        String digits = telephone.replaceAll("\\D", "");
        if (digits.length() < 8 || digits.length() > 15 || telephone.length() > 40) {
          errors.add("Le numéro de téléphone doit comporter entre 8 et 15 chiffres.");
        }
      }

      String effectiveMatricule = rawMatricule;
      boolean isExisting = false;
      String existingAccountLogin = null;

      if (!effectiveMatricule.isEmpty()) {
        if (effectiveMatricule.length() > 50) {
          errors.add("Le matricule ne peut pas dépasser 50 caractères.");
        } else if (!seenMatricules.add(effectiveMatricule)) {
          errors.add("Doublon de matricule dans le fichier : " + effectiveMatricule + ".");
        } else if (existingByMatricule.containsKey(effectiveMatricule)) {
          isExisting = true;
          existingAccountLogin = existingByMatricule.get(effectiveMatricule);
        }
      } else {
        effectiveMatricule = generateUniqueMatricule(reservedMatricules);
      }

      String effectiveLogin = null;
      if (createAccounts && !isExisting) {
        if (!rawLogin.isEmpty()) {
          try {
            String candidate = AccountProvisioningPolicy.login(rawLogin);
            if (!seenLogins.add(candidate)) {
              errors.add("Identifiant déjà utilisé ou en doublon : " + candidate + ".");
            } else {
              effectiveLogin = candidate;
            }
          } catch (ResponseStatusException ex) {
            errors.add(ex.getReason());
          }
        } else {
          effectiveLogin = deriveUniqueLogin(prenoms, nom, effectiveMatricule, seenLogins);
        }
      }

      String status;
      if (!errors.isEmpty()) {
        status = "ERREUR";
        errorCount++;
      } else if (isExisting) {
        status = "EXISTANT";
        existingCount++;
      } else {
        status = "VALIDE";
        validCount++;
      }

      evaluated.add(new ImportPreviewRow(
          raw.lineNumber(),
          effectiveMatricule,
          nom,
          prenoms,
          parsedBirthDate != null ? parsedBirthDate.toString() : "",
          normalizedEmail != null ? normalizedEmail : rawEmail,
          telephone,
          effectiveLogin,
          status,
          errors,
          existingAccountLogin));
    }

    return new ImportPreviewResult(evaluated.size(), validCount, errorCount, existingCount, evaluated);
  }

  private List<RawRow> parseFile(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aucun fichier fourni.");
    }
    String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
    if (filename.endsWith(".xlsx") || filename.endsWith(".xls")) {
      return parseExcel(file);
    }
    if (filename.endsWith(".csv") || filename.endsWith(".txt") || filename.isEmpty()) {
      return parseCsv(file);
    }
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "Format non pris en charge. Utilisez un fichier Excel (.xlsx) ou CSV (.csv).");
  }

  private List<RawRow> parseExcel(MultipartFile file) {
    try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
      if (workbook.getNumberOfSheets() == 0) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le classeur Excel ne contient aucune feuille.");
      }
      Sheet sheet = workbook.getSheetAt(0);
      DataFormatter formatter = new DataFormatter(Locale.ROOT);
      Row headerRow = sheet.getRow(sheet.getFirstRowNum());
      if (headerRow == null) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La feuille Excel est vide.");
      }
      Map<Integer, String> headerIndex = new LinkedHashMap<>();
      for (int c = 0; c < headerRow.getLastCellNum(); c++) {
        String key = normalizeHeader(formatter.formatCellValue(headerRow.getCell(c)));
        if (!key.isEmpty()) {
          headerIndex.put(c, key);
        }
      }
      validateHeaders(headerIndex.values());

      List<RawRow> rows = new ArrayList<>();
      for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
        Row row = sheet.getRow(r);
        if (row == null) continue;
        Map<String, String> values = new HashMap<>();
        boolean nonEmpty = false;
        for (Map.Entry<Integer, String> entry : headerIndex.entrySet()) {
          Cell cell = row.getCell(entry.getKey());
          String text = formatExcelCell(cell, formatter);
          if (!text.isEmpty()) nonEmpty = true;
          values.put(entry.getValue(), text);
        }
        if (nonEmpty) {
          rows.add(new RawRow(r + 1, values));
          if (rows.size() > MAX_ROWS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Le fichier dépasse la limite autorisée de " + MAX_ROWS + " lignes.");
          }
        }
      }
      if (rows.isEmpty()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aucune ligne de données trouvée dans le fichier.");
      }
      return rows;
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Lecture du fichier Excel impossible : vérifiez qu’il s’agit d’un classeur .xlsx valide.");
    }
  }

  private List<RawRow> parseCsv(MultipartFile file) {
    try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
      String headerLine = reader.readLine();
      if (headerLine == null || headerLine.isBlank()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fichier CSV est vide.");
      }
      if (headerLine.startsWith("\uFEFF")) {
        headerLine = headerLine.substring(1);
      }
      char delimiter = headerLine.contains(";") ? ';' : ',';
      List<String> headers = splitCsvLine(headerLine, delimiter).stream()
          .map(this::normalizeHeader)
          .toList();
      validateHeaders(headers);

      List<RawRow> rows = new ArrayList<>();
      String line;
      int lineNumber = 1;
      while ((line = reader.readLine()) != null) {
        lineNumber++;
        if (line.isBlank()) continue;
        List<String> cols = splitCsvLine(line, delimiter);
        Map<String, String> values = new HashMap<>();
        boolean nonEmpty = false;
        for (int i = 0; i < headers.size(); i++) {
          String key = headers.get(i);
          if (key.isEmpty()) continue;
          String val = i < cols.size() ? cols.get(i).trim() : "";
          if (!val.isEmpty()) nonEmpty = true;
          values.put(key, val);
        }
        if (nonEmpty) {
          rows.add(new RawRow(lineNumber, values));
          if (rows.size() > MAX_ROWS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Le fichier dépasse la limite autorisée de " + MAX_ROWS + " lignes.");
          }
        }
      }
      if (rows.isEmpty()) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aucune ligne de données trouvée dans le fichier.");
      }
      return rows;
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lecture du fichier CSV impossible.");
    }
  }

  private void validateHeaders(Iterable<String> headers) {
    Set<String> set = new HashSet<>();
    for (String h : headers) set.add(h);
    if (!set.contains("nom") || !set.contains("prenoms")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "En-têtes obligatoires manquants : les colonnes « nom » et « prenoms » sont requises.");
    }
  }

  private String formatExcelCell(Cell cell, DataFormatter formatter) {
    if (cell == null) return "";
    if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue().toLocalDate().toString();
    }
    return formatter.formatCellValue(cell).trim();
  }

  private List<String> splitCsvLine(String line, char delimiter) {
    List<String> fields = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean inQuotes = false;
    for (int i = 0; i < line.length(); i++) {
      char ch = line.charAt(i);
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
          current.append('"');
          i++;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (ch == delimiter && !inQuotes) {
        fields.add(current.toString());
        current.setLength(0);
      } else {
        current.append(ch);
      }
    }
    fields.add(current.toString());
    return fields;
  }

  private String normalizeHeader(String raw) {
    String clean = Normalizer.normalize(trim(raw), Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT)
        .replaceAll("[\\s-]+", "_");
    return switch (clean) {
      case "prenom", "prénoms" -> "prenoms";
      case "date_de_naissance", "naissance", "datenaissance" -> "date_naissance";
      case "courriel", "mail", "e_mail" -> "email";
      case "tel", "telephone_mobile", "contact" -> "telephone";
      case "identifiant", "username" -> "login";
      default -> clean;
    };
  }

  private LocalDate parseDate(String raw) {
    try {
      return LocalDate.parse(raw);
    } catch (DateTimeParseException ignored) {
      try {
        return LocalDate.parse(raw, FR_DATE);
      } catch (DateTimeParseException ignoredFr) {
        return null;
      }
    }
  }

  private Map<String, String> loadExistingMatricules() {
    Map<String, String> map = new HashMap<>();
    jdbc.query("""
        select upper(e.matricule) as matricule, u.login
        from etudiant e
        left join utilisateur u on u.etudiant_id = e.id
        """, rs -> {
      map.put(rs.getString("matricule"), rs.getString("login"));
    });
    return map;
  }

  private Set<String> loadLowerSet(String sql) {
    return new HashSet<>(jdbc.queryForList(sql, String.class));
  }

  private String generateUniqueMatricule(Set<String> reserved) {
    String year = String.valueOf(LocalDate.now().getYear());
    for (int i = 0; i < 20; i++) {
      String candidate = "ENI-" + year + "-" + String.format("%06d", RANDOM.nextInt(1_000_000));
      if (reserved.add(candidate)) return candidate;
    }
    String fallback = "ENI-" + year + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    reserved.add(fallback);
    return fallback;
  }

  private String deriveUniqueLogin(String prenoms, String nom, String matricule, Set<String> usedLogins) {
    String base = slugify(prenoms.split("\\s+")[0] + "." + nom);
    if (base.length() < 3) {
      base = slugify(matricule);
    }
    if (base.length() > 68) {
      base = base.substring(0, 68);
    }
    if (usedLogins.add(base)) return base;
    for (int suffix = 2; suffix < 1000; suffix++) {
      String candidate = base + suffix;
      if (usedLogins.add(candidate)) return candidate;
    }
    String fallback = slugify(matricule) + "-" + RANDOM.nextInt(1000, 9999);
    usedLogins.add(fallback);
    return fallback;
  }

  private String slugify(String value) {
    String normalized = Normalizer.normalize(trim(value), Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT)
        .replaceAll("[^a-z0-9._-]+", ".")
        .replaceAll("\\.{2,}", ".")
        .replaceAll("^\\.|\\.$", "");
    return normalized;
  }

  private String generateInitialPassword() {
    StringBuilder sb = new StringBuilder(INITIAL_PASSWORD_LENGTH);
    for (int i = 0; i < INITIAL_PASSWORD_LENGTH; i++) {
      sb.append(PASSWORD_ALPHABET.charAt(RANDOM.nextInt(PASSWORD_ALPHABET.length())));
    }
    return sb.toString();
  }

  private String trim(String value) {
    return value == null ? "" : value.trim();
  }

  private String normalizeUpper(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private record RawRow(int lineNumber, Map<String, String> values) {}

  public record ImportPreviewRow(
      int lineNumber,
      String matricule,
      String nom,
      String prenoms,
      String dateNaissance,
      String email,
      String telephone,
      String suggestedLogin,
      String status,
      List<String> errors,
      String existingAccountLogin) {}

  public record ImportPreviewResult(
      int totalRows,
      int validCount,
      int errorCount,
      int existingCount,
      List<ImportPreviewRow> rows) {}

  public record CreatedAccountCredential(
      String matricule,
      String nom,
      String prenoms,
      String login,
      String email,
      String initialPassword) {}

  public record ImportCommitResult(
      int createdStudents,
      int createdAccounts,
      int skippedExisting,
      List<CreatedAccountCredential> credentials) {}
}
