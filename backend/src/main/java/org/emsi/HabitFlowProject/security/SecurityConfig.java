package org.emsi.HabitFlowProject.security;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.entity.Client;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.MvcRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.handler.HandlerMappingIntrospector;

import java.util.Arrays;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@EnableMethodSecurity(securedEnabled = true)
public class SecurityConfig {

    private static final String[] JSON_AUTH_ROUTES = {
            "/auth/register", "/auth/login", "/auth/google", "/auth/refresh",
            "/auth/logout", "/auth/forgot-password", "/auth/reset-password"
    };
    private static final MediaType JSON_SUFFIX = MediaType.valueOf("application/*+json");

    private final JwtFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;
    private final WebhookRateLimitingFilter webhookRateLimitingFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, HandlerMappingIntrospector introspector)
            throws Exception {
        var mvc = new MvcRequestMatcher.Builder(introspector);
        var jsonAuthPosts = new OrRequestMatcher(Arrays.stream(JSON_AUTH_ROUTES)
                .<RequestMatcher>map(path -> mvc.pattern(HttpMethod.POST, path)).toList());
        http.
                cors(Customizer.withDefaults()).
                // Les endpoints publics reçoivent des identifiants explicites en JSON.
                // Les écritures authentifiées exigent un JWT dans le header Authorization.
                csrf(csrf -> csrf.ignoringRequestMatchers(
                        new AndRequestMatcher(jsonAuthPosts, request -> isJson(request.getContentType())),
                        mvc.pattern(HttpMethod.POST, "/api/client/habits"),
                        mvc.pattern(HttpMethod.POST, "/api/client/habits/{id}/goals"),
                        mvc.pattern(HttpMethod.POST, "/api/client/habits/{id}/records"),
                        mvc.pattern(HttpMethod.POST, "/api/client/habits/{habitId}/reminders"),
                        mvc.pattern(HttpMethod.POST, "/api/notifications/tokens"),
                        mvc.pattern(HttpMethod.POST, "/api/notifications/test"),
                        mvc.pattern(HttpMethod.POST, "/api/client/categories"),
                        mvc.pattern(HttpMethod.POST, "/api/admin/categories"),
                        mvc.pattern(HttpMethod.PUT, "/api/client/habits/{id}"),
                        mvc.pattern(HttpMethod.PUT, "/api/client/goals/{id}"),
                        mvc.pattern(HttpMethod.PUT, "/api/client/records/{id}"),
                        mvc.pattern(HttpMethod.PUT, "/api/client/habits/{habitId}/reminders/{reminderId}"),
                        mvc.pattern(HttpMethod.PUT, "/api/notifications/preferences"),
                        mvc.pattern(HttpMethod.PUT, "/api/admin/clients/{id}/roles"),
                        mvc.pattern(HttpMethod.PUT, "/api/client/categories/{id}"),
                        mvc.pattern(HttpMethod.PUT, "/api/admin/categories/{id}"),
                        mvc.pattern(HttpMethod.PUT, "/client/profile"),
                        mvc.pattern(HttpMethod.PUT, "/client/profile/picture"),
                        mvc.pattern(HttpMethod.PUT, "/client/profile/password"),
                        mvc.pattern(HttpMethod.PUT, "/client/profile/notifications"),
                        mvc.pattern(HttpMethod.PATCH, "/api/admin/clients/{id}/block"),
                        mvc.pattern(HttpMethod.PATCH, "/api/admin/clients/{id}/unblock"),
                        mvc.pattern(HttpMethod.PATCH, "/api/notifications/{id}/read"),
                        mvc.pattern(HttpMethod.PATCH, "/api/notifications/read-all"),
                        mvc.pattern(HttpMethod.PATCH, "/api/client/habits/{habitId}/reminders/{reminderId}/enabled"),
                        mvc.pattern(HttpMethod.DELETE, "/api/client/habits/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/client/goals/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/client/records/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/client/habits/{habitId}/reminders/{reminderId}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/notifications/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/client/categories/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/admin/categories/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/api/admin/clients/{id}"),
                        mvc.pattern(HttpMethod.DELETE, "/client/profile"))).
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
                                        .requestMatchers("/api/admin/**")
                                        .access((authentication, context) -> new AuthorizationDecision(
                                                authentication.get().getPrincipal() instanceof UserDetails user
                                                        && user.isEnabled()
                                                        && user.isAccountNonLocked()
                                                        && user.getAuthorities().stream()
                                                        .anyMatch(authority -> "ADMIN".equals(authority.getAuthority()))))
                                        .requestMatchers("/api/client/habits", "/api/client/habits/**",
                                                "/api/client/goals", "/api/client/goals/**",
                                                "/api/client/records", "/api/client/records/**",
                                                "/api/client/progress/**", "/api/notifications", "/api/notifications/**",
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

    private static boolean isJson(String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            var mediaType = MediaType.parseMediaType(contentType);
            return mediaType.isConcrete()
                    && (MediaType.APPLICATION_JSON.includes(mediaType) || JSON_SUFFIX.includes(mediaType));
        } catch (InvalidMediaTypeException exception) {
            return false;
        }
    }
}
