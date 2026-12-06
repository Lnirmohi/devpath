package dev.devpath.platform.security;

import dev.devpath.platform.web.Problems;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Protects the endpoints that use the refresh cookie (ADR-0012, ADR-0018). On top of SameSite=Strict, a request must
 * carry the custom header and an Origin that matches an allowed origin. A browser will not add the header on a
 * cross-site form post, and cross-site scripts cannot set it without a CORS preflight that this API never grants.
 * With no allowed origin configured, every such request is refused.
 */
final class CookieEndpointGuard extends OncePerRequestFilter {

    static final String HEADER = "X-DevPath-CSRF";

    private final Set<String> paths;
    private final Set<String> allowedOrigins;
    private final JsonMapper json;

    CookieEndpointGuard(Set<String> paths, String allowedOriginsCsv, JsonMapper json) {
        this.paths = paths;
        this.allowedOrigins = Arrays.stream(allowedOriginsCsv.split(","))
                .map(CookieEndpointGuard::origin)
                .filter(origin -> !origin.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !paths.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean headerOk = "1".equals(request.getHeader(HEADER));
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        boolean originOk =
                origin != null && allowedOrigins.contains(origin.strip().toLowerCase(Locale.ROOT));
        if (headerOk && originOk) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(
                response.getOutputStream(),
                Problems.of(HttpStatus.FORBIDDEN, "This request is not allowed from here.", request));
    }

    /** Reduces a configured URL to scheme://host[:port], lower case, or empty if it is not a URL. */
    static String origin(String configured) {
        String trimmed = configured.strip();
        if (trimmed.isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(trimmed);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return "";
            }
            String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
            return (uri.getScheme() + "://" + uri.getHost() + port).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
