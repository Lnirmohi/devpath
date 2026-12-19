package dev.devpath.identity.web;

import dev.devpath.identity.session.SessionService;
import org.springframework.http.ResponseCookie;

/** The refresh-token cookie (ADR-0012): HttpOnly, Secure, SameSite=Strict, scoped to /api/auth. */
final class RefreshCookie {

    static final String NAME = "__Secure-refresh";
    static final String PATH = "/api/auth";

    private RefreshCookie() {}

    static ResponseCookie issue(String token) {
        return ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(SessionService.REFRESH_LIFETIME)
                .build();
    }

    /** Same name, path and attributes as {@link #issue}, expired, so the browser removes the cookie. */
    static ResponseCookie clear() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(0)
                .build();
    }
}
