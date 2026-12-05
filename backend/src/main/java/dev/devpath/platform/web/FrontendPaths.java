package dev.devpath.platform.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;

/**
 * Which requests belong to the built frontend. Everything the backend exposes lives under a reserved prefix, and a test
 * fails if a controller is mapped anywhere else.
 */
public final class FrontendPaths {

    private static final Set<String> RESERVED = Set.of("api", "actuator", "v3", "error");

    private FrontendPaths() {}

    public static boolean matches(HttpServletRequest request) {
        String method = request.getMethod();
        if (!method.equals("GET") && !method.equals("HEAD")) {
            return false;
        }
        return isFrontend(
                request.getRequestURI().substring(request.getContextPath().length()));
    }

    static boolean isFrontend(String path) {
        String relative = path.startsWith("/") ? path.substring(1) : path;
        int slash = relative.indexOf('/');
        return !RESERVED.contains(slash < 0 ? relative : relative.substring(0, slash));
    }
}
