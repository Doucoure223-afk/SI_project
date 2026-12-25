package ml.eniabt.si.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.config.Customizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {
  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      AuthThrottleService authThrottleService,
      @Value("${app.security.require-https:false}") boolean requireHttps) throws Exception {
    http.csrf(csrf -> csrf.disable()).cors(cors -> {})
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(basic -> basic.authenticationEntryPoint((request, response, authException) -> {
          if (authException instanceof DisabledException) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"status\":401,\"code\":\"ACCOUNT_DISABLED\",\"message\":\"Ce compte est désactivé. Contactez l'administration.\"}");
            return;
          }
          response.setStatus(HttpStatus.UNAUTHORIZED.value());
          response.setContentType("application/json;charset=UTF-8");
          response.getWriter().write("{\"status\":401,\"code\":\"INVALID_CREDENTIALS\",\"message\":\"Identifiant ou mot de passe incorrect.\"}");
        }))
        .addFilterBefore(new OncePerRequestFilter() {
          @Override
          protected void doFilterInternal(
              HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
              throws ServletException, IOException {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Basic ")) {
              try {
                String decoded = new String(
                    Base64.getDecoder().decode(header.substring(6).trim()),
                    StandardCharsets.UTF_8);
                int idx = decoded.indexOf(':');
                String login = idx > 0 ? decoded.substring(0, idx) : decoded;
                if (authThrottleService.isBlocked(login, request.getRemoteAddr())) {
                  response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                  response.setContentType("application/json;charset=UTF-8");
                  response.getWriter().write("{\"message\":\"Trop de tentatives échouées. Réessayez dans quelques minutes.\"}");
                  return;
                }
              } catch (IllegalArgumentException ignored) {
                // Malformed header will be rejected by BasicAuthenticationFilter.
              }
            }
            filterChain.doFilter(request, response);
          }
        }, BasicAuthenticationFilter.class)
        .authorizeHttpRequests(requests -> requests
            .requestMatchers("/api/workflows/**").denyAll()
            .requestMatchers("/api/auth/me").authenticated()
            .requestMatchers("/api/auth/password-reset/confirm").permitAll()
            .requestMatchers("/api/admin/**").hasAuthority("ADMIN")
            .requestMatchers("/api/etudiants/me/**").hasAuthority("ETUDIANT")
            .requestMatchers("/api/enseignants/me/**").hasAuthority("ENSEIGNANT")
            .requestMatchers("/api/departements/**").hasAnyAuthority("ADMIN", "RESPONSABLE_DEPARTEMENT")
            .requestMatchers("/api/etudiants").hasAuthority("ADMIN")
            .requestMatchers("/api/referentiel/departements", "/actuator/health").permitAll()
            .requestMatchers("/api/dashboard", "/api/agenda", "/api/referentiel/programmes").authenticated()
            .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
            .requestMatchers("/error").permitAll()
            .anyRequest().authenticated());
    if (requireHttps) http.redirectToHttps(Customizer.withDefaults());
    return http.build();
  }

  @Bean
  ApplicationListener<AuthenticationSuccessEvent> authSuccessListener(
      JdbcTemplate jdbc, AuthThrottleService authThrottleService) {
    return event -> {
      String login = event.getAuthentication().getName();
      String ip = event.getAuthentication().getDetails() instanceof WebAuthenticationDetails details
          ? details.getRemoteAddress() : "";
      authThrottleService.recordSuccess(login, ip);
      jdbc.update("update utilisateur set derniere_connexion = now() where login = ?", login);
    };
  }

  @Bean
  ApplicationListener<AuthenticationFailureBadCredentialsEvent> authFailureListener(
      AuthThrottleService authThrottleService) {
    return event -> {
      String login = event.getAuthentication().getName();
      String ip = event.getAuthentication().getDetails() instanceof WebAuthenticationDetails details
          ? details.getRemoteAddress() : "";
      authThrottleService.recordFailure(login, ip);
    };
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  DaoAuthenticationProvider authenticationProvider(
      UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
    var provider = new DaoAuthenticationProvider(userDetailsService);
    provider.setPasswordEncoder(passwordEncoder);
    // Vérifier le mot de passe avant de signaler un compte désactivé (anti-énumération).
    provider.setPreAuthenticationChecks(user -> {});
    provider.setPostAuthenticationChecks(user -> {
      if (!user.isEnabled()) {
        throw new DisabledException("Ce compte est désactivé. Contactez l'administration.");
      }
    });
    return provider;
  }

  @Bean
  UserDetailsService userDetailsService(
      JdbcTemplate jdbc,
      @Value("${app.security.reject-demo-admin:false}") boolean rejectDemoAdmin) {
    return login -> {
      var users = jdbc.queryForList("select id, login, mot_de_passe_hash, statut from utilisateur where login = ?", login);
      if (users.isEmpty()) throw new org.springframework.security.core.userdetails.UsernameNotFoundException(login);
      var user = users.getFirst();
      boolean active = "ACTIF".equals(user.get("statut"));
      if (rejectDemoAdmin && "admin".equals(login)
          && "{noop}change-me".equals(user.get("mot_de_passe_hash"))) {
        throw new org.springframework.security.core.userdetails.UsernameNotFoundException(login);
      }
      var roles = jdbc.queryForList("select r.code from role r join utilisateur_role ur on ur.role_id = r.id where ur.utilisateur_id = ? and ur.date_debut <= current_date and (ur.date_fin is null or ur.date_fin >= current_date)", String.class, user.get("id"));
      return User.withUsername((String) user.get("login"))
          .password((String) user.get("mot_de_passe_hash"))
          .disabled(!active)
          .authorities(roles.toArray(String[]::new))
          .build();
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
