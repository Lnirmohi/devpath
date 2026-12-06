package dev.devpath.identity.web;

import dev.devpath.identity.account.EmailVerificationService;
import dev.devpath.identity.account.RegistrationService;
import dev.devpath.platform.web.Problems;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    record MessageResponse(String message) {}

    private final RegistrationService registration;
    private final EmailVerificationService verification;

    AuthController(RegistrationService registration, EmailVerificationService verification) {
        this.registration = registration;
        this.verification = verification;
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
}
