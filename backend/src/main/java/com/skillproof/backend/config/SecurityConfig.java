package com.skillproof.backend.config;

import com.skillproof.backend.security.JwtAuthenticationFilter;
import com.skillproof.backend.common.api.JsonSecurityExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {
  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
      JsonSecurityExceptionHandler securityErrors)
      throws Exception {
    return http
        .csrf(csrf -> csrf.disable())
        .cors(Customizer.withDefaults())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/api/v1/ops/bootstrap/first-admin").permitAll()
            .requestMatchers("/api/v1/auth/register", "/api/v1/auth/login",
                "/api/v1/auth/refresh", "/api/v1/auth/verify-email",
                "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password",
                "/api/v1/auth/oauth/google",
                "/actuator/health", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
            .requestMatchers("/api/v1/commerce/zalopay/callback").permitAll()
            .requestMatchers("/api/v1/public/certificates/**").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/organization-invitations/*").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/community/content", "/api/v1/community/content/*",
                "/api/v1/community/content/*/reviews", "/api/v1/community/content/*/comments").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/courses/*/feedback").permitAll()
            // The handshake is authenticated by a short-lived, single-use Redis ticket
            // in BattleWebSocketHandshakeInterceptor, not by a JWT in the upgrade request.
            .requestMatchers("/ws/realtime").permitAll()
            .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
            .anyRequest().authenticated())
        .exceptionHandling(errors -> errors.authenticationEntryPoint(securityErrors).accessDeniedHandler(securityErrors))
        .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
        .build();
  }
}
