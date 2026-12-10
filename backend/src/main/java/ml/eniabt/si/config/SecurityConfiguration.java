package ml.eniabt.si.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {
  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      @Value("${app.security.require-https:false}") boolean requireHttps) throws Exception {
    http.csrf(csrf -> csrf.disable()).cors(cors -> {})
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(basic -> {})
        .authorizeHttpRequests(requests -> requests.requestMatchers("/api/workflows/**").denyAll().requestMatchers("/api/admin/**").hasAuthority("ADMIN").requestMatchers("/api/etudiants/me/**").hasAuthority("ETUDIANT").requestMatchers("/api/enseignants/me/**").hasAuthority("ENSEIGNANT").requestMatchers("/api/departements/**").hasAnyAuthority("ADMIN", "RESPONSABLE_DEPARTEMENT").requestMatchers("/api/etudiants").hasAuthority("ADMIN").requestMatchers("/api/referentiel/departements").permitAll().requestMatchers("/api/**", "/actuator/health", "/swagger-ui/**", "/swagger-ui.html", "/api-docs/**").permitAll().anyRequest().denyAll());
    if (requireHttps) http.redirectToHttps(Customizer.withDefaults());
    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  UserDetailsService userDetailsService(
      JdbcTemplate jdbc,
      @Value("${app.security.reject-demo-admin:false}") boolean rejectDemoAdmin) {
    return login -> {
      var users = jdbc.queryForList("select id, login, mot_de_passe_hash, statut from utilisateur where login = ?", login);
      if (users.isEmpty() || !"ACTIF".equals(users.getFirst().get("statut"))) throw new org.springframework.security.core.userdetails.UsernameNotFoundException(login);
      var user = users.getFirst();
      if (rejectDemoAdmin && "admin".equals(login)
          && "{noop}change-me".equals(user.get("mot_de_passe_hash"))) {
        throw new org.springframework.security.core.userdetails.UsernameNotFoundException(login);
      }
      var roles = jdbc.queryForList("select r.code from role r join utilisateur_role ur on ur.role_id = r.id where ur.utilisateur_id = ? and ur.date_debut <= current_date and (ur.date_fin is null or ur.date_fin >= current_date)", String.class, user.get("id"));
      return User.withUsername((String) user.get("login")).password((String) user.get("mot_de_passe_hash")).authorities(roles.toArray(String[]::new)).build();
    };
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(
      @Value("${app.cors.allowed-origin:http://localhost:5173}") String allowedOrigin) {
    var configuration = new CorsConfiguration();
    configuration.addAllowedOrigin(allowedOrigin);
    configuration.addAllowedMethod("GET");
    configuration.addAllowedMethod("POST");
    configuration.addAllowedMethod("PUT");
    configuration.addAllowedMethod("DELETE");
    configuration.addAllowedHeader("*");
    var source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", configuration);
    return source;
  }
}
