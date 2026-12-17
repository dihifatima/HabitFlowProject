package org.emsi.HabitFlowProject.security;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.entity.Client;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@EnableMethodSecurity(securedEnabled = true)
public class SecurityConfig {

    private final JwtFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;
    private final WebhookRateLimitingFilter webhookRateLimitingFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.
                cors(Customizer.withDefaults()).
                // Ces routes utilisent un JWT Bearer, un jeton explicite dans le corps
                // ou un code ponctuel. Aucune identité n'est lue depuis un cookie.
                csrf(csrf -> csrf.ignoringRequestMatchers(
                        "/auth/register", "/auth/login", "/auth/google",
                        "/auth/refresh", "/auth/logout", "/auth/forgot-password",
                        "/auth/reset-password", "/auth/activate-account",
                        "/client/profile", "/client/profile/**", "/api/client/**",
                        "/api/admin/**", "/api/notifications/**", "/api/webhooks/github/**")).
                authorizeHttpRequests(
                        req->
                                req.requestMatchers(
                                                "/auth/register",
                                                "/auth/login",
                                                "/auth/refresh",
                                                "/auth/logout",
                                                "/auth/forgot-password",
                                                "/auth/reset-password",
                                                "/auth/activate-account",
                                                "/auth/google",
                                                "/v2/api-docs", "/v3/api-docs", "/v3/api-docs/**",
                                                "/swagger-resources", "/swagger-resources/**",
                                                "/configuration/ui", "/configuration/security",
                                                "/swagger-ui/**", "/swagger-ui.html",
                                                "/api-docs", "/api-docs/**",
                                                "/webjars/**",
                                                "/api/connectors/github/callback",
                                                "/api/webhooks/github/**",
                                                "/actuator/health",
                                                "/actuator/health/liveness",
                                                "/actuator/health/readiness",
                                                "/actuator/prometheus",
                                                "/error"


                                        ).permitAll()
                                        .requestMatchers("/api/admin/**").hasAuthority("ADMIN")
                                        .requestMatchers("/api/client/habits", "/api/client/habits/**",
                                                "/api/client/goals", "/api/client/goals/**",
                                                "/api/client/records", "/api/client/records/**",
                                                "/api/client/categories", "/api/client/categories/**")
                                        .access((authentication, context) -> new AuthorizationDecision(
                                                authentication.get().getPrincipal() instanceof Client client
                                                        && client.isEnabled()
                                                        && client.isAccountNonLocked()
                                                        && client.getAuthorities().stream()
                                                        .anyMatch(authority -> "CLIENT".equals(authority.getAuthority()))))
                                        .requestMatchers("/api/client/**").hasAuthority("CLIENT")
                                        .anyRequest().authenticated()

                ).sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler))

                .authenticationProvider(authenticationProvider)
                .addFilterBefore(webhookRateLimitingFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
