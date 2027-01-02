package ml.eniabt.si.admin;

import ml.eniabt.si.admin.StudentRecordImportService.ImportCommitResult;
import ml.eniabt.si.admin.StudentRecordImportService.ImportPreviewResult;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/students/import")
public class StudentRecordImportController {
  private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
  private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv; charset=UTF-8");

  private final StudentRecordImportService importService;

  public StudentRecordImportController(StudentRecordImportService importService) {
    this.importService = importService;
  }

  @GetMapping("/template")
  public ResponseEntity<byte[]> template(@RequestParam(defaultValue = "xlsx") String format) {
    boolean csv = "csv".equalsIgnoreCase(format);
    byte[] body = csv ? importService.generateCsvTemplate() : importService.generateXlsxTemplate();
    String filename = csv ? "modele_dossiers_etudiants.csv" : "modele_dossiers_etudiants.xlsx";
    MediaType contentType = csv ? CSV_MEDIA_TYPE : XLSX_MEDIA_TYPE;

    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
        .contentType(contentType)
        .body(body);
  }

  @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ImportPreviewResult preview(
      @RequestParam("file") MultipartFile file,
      @RequestParam(defaultValue = "false") boolean createAccounts) {
    return importService.preview(file, createAccounts);
  }

  @PostMapping(value = "/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public ImportCommitResult commit(
      @RequestParam("file") MultipartFile file,
      @RequestParam(defaultValue = "false") boolean createAccounts,
      Authentication authentication) {
    return importService.commit(file, createAccounts, authentication.getName());
  }
}
