package dev.devpath.identity.web;

import dev.devpath.identity.account.EmailVerificationService;
import dev.devpath.identity.account.RegistrationService;
import dev.devpath.identity.account.UserRepository;
import dev.devpath.identity.session.AccessTokens;
import dev.devpath.identity.session.LoginService;
import dev.devpath.identity.session.LoginService.LoggedIn;
import dev.devpath.identity.session.RefreshOutcome;
import dev.devpath.identity.session.SessionService;
import dev.devpath.platform.web.Problems;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    // Generous upper bounds only protect memory; the real rules live in the services.
    record RegisterRequest(
            @NotNull @Size(max = 1000) String email,
            @NotNull @Size(max = 1000) String password) {}

    record VerifyEmailRequest(@NotNull @Size(max = 1000) String token) {}

    record LoginRequest(
            @NotNull @Size(max = 1000) String email,
            @NotNull @Size(max = 1000) String password) {}

    record UserSummary(UUID id, String email) {}

    record LoginResponse(String accessToken, String tokenType, long expiresIn, UserSummary user) {}

    record CurrentUser(UUID id, String email, boolean emailVerified) {}

    record MessageResponse(String message) {}

    record RefreshResponse(String accessToken, String tokenType, long expiresIn) {}

    private final RegistrationService registration;
    private final EmailVerificationService verification;
    private final LoginService login;
    private final SessionService sessions;
    private final UserRepository users;

    AuthController(
            RegistrationService registration,
            EmailVerificationService verification,
            LoginService login,
            SessionService sessions,
            UserRepository users) {
        this.registration = registration;
        this.verification = verification;
        this.login = login;
        this.sessions = sessions;
        this.users = users;
    }

    @Operation(summary = "Start sign-up. The answer is the same whether or not the address is already registered.")
    @ApiResponse(responseCode = "202", description = "Check your email")
    @PostMapping("/register")
    ResponseEntity<MessageResponse> register(@Valid @RequestBody RegisterRequest request) {
        registration.register(request.email(), request.password());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new MessageResponse("If this address can be registered, we have sent an email to it."));
    }

    @Operation(summary = "Confirm an email address with the token from the verification link.")
    @ApiResponse(responseCode = "204", description = "Email verified")
    @PostMapping("/verify-email")
    ResponseEntity<?> verifyEmail(@Valid @RequestBody VerifyEmailRequest request, HttpServletRequest http) {
        if (verification.verify(request.token())) {
            return ResponseEntity.noContent().build();
        }
        ProblemDetail problem = Problems.of(HttpStatus.BAD_REQUEST, "This link is invalid or has expired.", http);
        problem.setProperty("code", "INVALID_TOKEN");
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    @Operation(
            summary =
                    "Sign in. Every failure gives the same 401. Needs the X-DevPath-CSRF header and an allowed Origin.")
    @ApiResponse(responseCode = "200", description = "Signed in; the refresh token is set as a cookie")
    @PostMapping("/login")
    ResponseEntity<?> login(
            @Valid @RequestBody LoginRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            HttpServletRequest http) {
        LoggedIn result;
        try {
            result = login.login(request.email(), request.password(), userAgent);
        } catch (LoginService.InvalidCredentialsException e) {
            ProblemDetail problem = Problems.of(HttpStatus.UNAUTHORIZED, e.getMessage(), http);
            problem.setProperty("code", "INVALID_CREDENTIALS");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        RefreshCookie.issue(result.session().refreshToken()).toString())
                .body(new LoginResponse(
                        result.session().accessToken(),
                        "Bearer",
                        AccessTokens.LIFETIME.toSeconds(),
                        new UserSummary(result.userId(), result.email())));
    }

    @Operation(
            summary =
                    "Get a new access token with the refresh cookie. Needs the X-DevPath-CSRF header and an allowed Origin.",
            description = "Normally rotates the refresh cookie. A second request with the same cookie within 10 seconds"
                    + " (two tabs refreshing at once) gets an access token and no new cookie. Every failure gives the"
                    + " same 401 and clears the cookie.")
    @ApiResponse(
            responseCode = "200",
            description = "A new access token; a new refresh cookie unless inside the grace window")
    @ApiResponse(responseCode = "401", description = "Sign in again. The refresh cookie is cleared")
    @PostMapping("/refresh")
    ResponseEntity<?> refresh(
            @CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken, HttpServletRequest http) {
        RefreshOutcome outcome = sessions.refresh(refreshToken);
        return switch (outcome) {
            case RefreshOutcome.Rotated rotated ->
                ResponseEntity.ok()
                        .header(
                                HttpHeaders.SET_COOKIE,
                                RefreshCookie.issue(rotated.refreshToken()).toString())
                        .body(new RefreshResponse(rotated.accessToken(), "Bearer", AccessTokens.LIFETIME.toSeconds()));
            case RefreshOutcome.GraceOnly grace ->
                ResponseEntity.ok()
                        .body(new RefreshResponse(grace.accessToken(), "Bearer", AccessTokens.LIFETIME.toSeconds()));
            case RefreshOutcome.Reused reused -> invalidRefresh(http);
            case RefreshOutcome.Invalid invalid -> invalidRefresh(http);
        };
    }

    private static ResponseEntity<?> invalidRefresh(HttpServletRequest http) {
        ProblemDetail problem = Problems.of(HttpStatus.UNAUTHORIZED, "Sign in to continue.", http);
        problem.setProperty("code", "INVALID_REFRESH");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, RefreshCookie.clear().toString())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    @Operation(
            summary =
                    "Sign out: ends the session of the refresh cookie. Needs the X-DevPath-CSRF header and an allowed Origin.",
            description = "Always 204 and clears the cookie, even when the cookie is missing or already revoked.")
    @ApiResponse(responseCode = "204", description = "Signed out")
    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken) {
        sessions.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, RefreshCookie.clear().toString())
                .build();
    }

    @Operation(summary = "The signed-in user.")
    @ApiResponse(responseCode = "200", description = "The user the access token belongs to")
    @SecurityRequirement(name = "bearer")
    @GetMapping("/me")
    ResponseEntity<?> me(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        return users.findById(UUID.fromString(jwt.getSubject()))
                .<ResponseEntity<?>>map(user ->
                        ResponseEntity.ok(new CurrentUser(user.getId(), user.getEmail(), user.isEmailVerified())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body(Problems.of(HttpStatus.UNAUTHORIZED, "Sign in to continue.", http)));
    }
}
