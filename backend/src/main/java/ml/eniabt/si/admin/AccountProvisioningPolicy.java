package ml.eniabt.si.admin;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class AccountProvisioningPolicy {
  private static final Pattern LOGIN_PATTERN = Pattern.compile("[A-Za-z0-9._-]{3,80}");
  private static final Pattern EMAIL_PATTERN = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");

  private AccountProvisioningPolicy() {}

  static String login(String value) {
    String login = value == null ? "" : value.trim().toLowerCase();
    if (!LOGIN_PATTERN.matcher(login).matches()) {
      throw badRequest("L’identifiant doit comporter 3 à 80 caractères valides.");
    }
    return login;
  }

  static String email(String value) {
    String email = value == null ? "" : value.trim().toLowerCase();
    if (!EMAIL_PATTERN.matcher(email).matches() || email.length() > 160) {
      throw badRequest("Une adresse électronique valide est obligatoire.");
    }
    return email;
  }

  static void initialPassword(String value) {
    if (value == null || value.length() < 12 || value.getBytes(StandardCharsets.UTF_8).length > 72) {
      throw badRequest("Le mot de passe initial doit comporter au moins 12 caractères et 72 octets UTF-8 au maximum.");
    }
  }

  private static ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
