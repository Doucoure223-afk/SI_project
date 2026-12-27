package ml.eniabt.si.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gestionnaire global des exceptions REST pour restituer des messages métier structurés
 * sans passer par le dispatch /error.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
    int status = ex.getStatusCode().value();
    String message = ex.getReason() != null && !ex.getReason().isBlank()
        ? ex.getReason()
        : "La requête a échoué.";
    return ResponseEntity.status(status).body(Map.of(
        "status", status,
        "code", ex.getStatusCode().toString(),
        "message", message));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
    Map<String, String> fieldErrors = new LinkedHashMap<>();
    ex.getBindingResult().getFieldErrors()
        .forEach(err -> fieldErrors.putIfAbsent(err.getField(), err.getDefaultMessage()));
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
        "status", HttpStatus.BAD_REQUEST.value(),
        "code", "VALIDATION_ERROR",
        "message", "Certains champs saisis sont invalides.",
        "fieldErrors", fieldErrors));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
        "status", HttpStatus.BAD_REQUEST.value(),
        "code", "MALFORMED_REQUEST",
        "message", "Format de requête invalide."));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
    String message = ex.getMessage() != null && !ex.getMessage().isBlank()
        ? ex.getMessage()
        : "Paramètre invalide.";
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
        "status", HttpStatus.BAD_REQUEST.value(),
        "code", "INVALID_ARGUMENT",
        "message", message));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
        "status", HttpStatus.CONFLICT.value(),
        "code", "DATA_INTEGRITY_CONFLICT",
        "message", "Opération impossible : cet enregistrement est lié à d'autres données ou enfreint une règle d'unicité."));
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
        "status", HttpStatus.FORBIDDEN.value(),
        "code", "ACCESS_DENIED",
        "message", "Ce compte ne dispose pas des droits nécessaires."));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
        "status", HttpStatus.INTERNAL_SERVER_ERROR.value(),
        "code", "INTERNAL_ERROR",
        "message", "Une erreur interne s’est produite lors du traitement de la demande. Veuillez réessayer ou contacter l’administrateur."));
  }
}
