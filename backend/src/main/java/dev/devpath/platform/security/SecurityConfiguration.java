package dev.devpath.platform.security;

import dev.devpath.platform.web.FrontendPaths;
import dev.devpath.platform.web.Problems;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import tools.jackson.databind.json.JsonMapper;

/** Deny by default (ADR-0008). Every public path is listed here and covered by a test. */
@Configuration
@EnableWebSecurity
class SecurityConfiguration {

    /** Endpoints that use the refresh cookie (ADR-0012). */
    private static final Set<String> COOKIE_PATHS = Set.of("/api/auth/login", "/api/auth/refresh", "/api/auth/logout");

    private static final DefaultBearerTokenResolver BEARER = new DefaultBearerTokenResolver();

    /**
     * POSTs under /api/auth are public or cookie-based, so a stale access token on them is ignored. Otherwise a tab
     * holding an expired token could not even log in or refresh.
     */
    private static String bearerToken(HttpServletRequest request) {
        if ("POST".equals(request.getMethod()) && request.getRequestURI().startsWith("/api/auth/")) {
            return null;
        }
        return BEARER.resolve(request);
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Environment environment,
            JsonMapper json,
            @Value("${devpath.security.allowed-origins:${devpath.public-base-url:}}") String allowedOrigins)
            throws Exception {
        boolean apiDocs = environment.acceptsProfiles(Profiles.of("dev"));
        http.authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    requests.requestMatchers("/actuator/health", "/actuator/health/**")
                            .permitAll();
                    requests.requestMatchers(
                                    HttpMethod.POST,
                                    "/api/auth/register",
                                    "/api/auth/verify-email",
                                    "/api/auth/login",
                                    "/api/auth/refresh",
                                    "/api/auth/logout")
                            .permitAll();
                    requests.requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated();
                    // The built frontend is public (ADR-0009).
                    requests.requestMatchers(FrontendPaths::matches).permitAll();
                    if (apiDocs) {
                        requests.requestMatchers("/v3/api-docs", "/v3/api-docs/**")
                                .permitAll();
                    }
                    requests.anyRequest().denyAll();
                })
                // No CSRF tokens (ADR-0012): JSON bodies cannot be sent cross-site without a CORS preflight,
                // and cookie-based endpoints add an Origin and custom-header check when they arrive.
                .csrf(csrf -> csrf.disable())
                // Created here, not as a bean, so it is not also registered as a servlet filter.
                .addFilterBefore(new CookieEndpointGuard(COOKIE_PATHS, allowedOrigins, json), AuthorizationFilter.class)
                .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults())
                        .bearerTokenResolver(SecurityConfiguration::bearerToken)
                        .authenticationEntryPoint((request, response, ex) ->
                                write(json, request, response, HttpStatus.UNAUTHORIZED, "Sign in to continue.")))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, ex) ->
                                write(json, request, response, HttpStatus.UNAUTHORIZED, "Sign in to continue."))
                        .accessDeniedHandler((request, response, ex) -> write(
                                json, request, response, HttpStatus.FORBIDDEN, "You do not have access to this.")));
        return http.build();
    }

    private static void write(
            JsonMapper json, HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), Problems.of(status, detail, request));
    }
}
