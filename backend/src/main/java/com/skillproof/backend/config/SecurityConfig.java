package com.skillproof.backend.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.skillproof.backend.identity.infrastructure.security.JwtAuthenticationFilter;
import com.skillproof.backend.identity.infrastructure.security.OAuth2LoginSuccessHandler;
import com.skillproof.backend.operations.activity.PersonalActivityFilter;
import com.skillproof.backend.realtime.contract.RealtimeTransport;

@Configuration
public class SecurityConfig {

  @Bean
  FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(
      JwtAuthenticationFilter filter) {
    var registration = new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  @Bean
  FilterRegistrationBean<PersonalActivityFilter> personalActivityFilterRegistration(
      PersonalActivityFilter filter) {
    var registration = new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtAuthenticationFilter jwtFilter,
      PersonalActivityFilter activityFilter,
      OAuth2LoginSuccessHandler oauthSuccessHandler,
      @Value("${spring.profiles.active:}") String activeProfiles,
      tools.jackson.databind.ObjectMapper json)
      throws Exception {

    // Register JWT first so another custom filter can anchor to its Spring Security order.
    http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
    http.addFilterAfter(activityFilter, JwtAuthenticationFilter.class);

    http.csrf(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
        .authorizeHttpRequests(
            authorization ->
                authorization
                    .requestMatchers(
                        org.springframework.http.HttpMethod.GET,
                        "/api/v1/courses",
                        "/api/v1/courses/*",
                        "/api/v1/courses/*/syllabus",
                        "/api/v1/library",
                        "/api/v1/library/*",
                        "/api/v1/payments/vnpay/ipn",
                        "/api/v1/payments/vnpay/return",
                        "/api/v1/payments/zalopay/callback")
                    .permitAll()
                    .requestMatchers(
                        "/health",
                        RealtimeTransport.PATH,
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/v3/api-docs/**",
                        "/api/v1/auth/register",
                        "/api/v1/auth/activate-access-invitation",
                        "/api/v1/public/certificates/**",
                        "/api/v1/public/learners/**",
                        "/api/v1/public/course-previews/**",
                        "/api/v1/courses/*/preview",
                        "/api/v1/public/organizations/**",
                        "/api/v1/public/courses/*/cover",
                        "/api/v1/public/feedback/**",
                        "/api/v1/analytics/events",
                        "/api/v1/auth/verify-email",
                        "/api/v1/auth/resend-verification",
                        "/api/v1/auth/login",
                        "/api/v1/auth/refresh",
                        "/api/v1/auth/logout",
                        "/api/v1/auth/forgot-password",
                        "/api/v1/auth/reset-password",
                        "/oauth2/**",
                        "/login/oauth2/**")
                    .permitAll()
                    .requestMatchers("/api/v1/admin/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            errors ->
                errors
                    .authenticationEntryPoint(
                        (request, response, exception) -> {
                          response.setStatus(401);
                          response.setContentType("application/json");
                          response
                              .getWriter()
                              .write(
                                  json.writeValueAsString(
                                      com.skillproof.backend.common.exception.ApiError.of(
                                          org.springframework.http.HttpStatus.UNAUTHORIZED,
                                          "UNAUTHORIZED",
                                          "Authentication" + " required",
                                          request.getRequestURI())));
                        })
                    .accessDeniedHandler(
                        (request, response, exception) -> {
                          response.setStatus(403);
                          response.setContentType("application/json");
                          response
                              .getWriter()
                              .write(
                                  json.writeValueAsString(
                                      com.skillproof.backend.common.exception.ApiError.of(
                                          org.springframework.http.HttpStatus.FORBIDDEN,
                                          "ACCESS_DENIED",
                                          "Permission" + " denied",
                                          request.getRequestURI())));
                        }));

    if (activeProfiles.contains("oauth")) {
      http.oauth2Login(oauth -> oauth.successHandler(oauthSuccessHandler));
    }

    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(
      @Value("${skillproof.cors.allowed-origin}") String allowedOrigin) {
    CorsConfiguration configuration = new CorsConfiguration();

    configuration.setAllowedOrigins(List.of(allowedOrigin));

    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

    configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));

    configuration.setAllowCredentials(true);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

    source.registerCorsConfiguration("/**", configuration);

    return source;
  }
}
