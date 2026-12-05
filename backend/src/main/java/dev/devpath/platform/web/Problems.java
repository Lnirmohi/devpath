package dev.devpath.platform.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds RFC 9457 problem details with the DevPath extensions (ADR-0005). */
public final class Problems {

    private Problems() {}

    public static ProblemDetail of(HttpStatusCode status, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        return extend(problem, request);
    }

    static ProblemDetail extend(ProblemDetail problem, HttpServletRequest request) {
        problem.setProperty("code", code(problem.getStatus()));
        problem.setProperty(RequestIdFilter.KEY, request.getAttribute(RequestIdFilter.KEY));
        return problem;
    }

    private static String code(int status) {
        HttpStatus known = HttpStatus.resolve(status);
        return known == null ? "HTTP_" + status : known.name();
    }
}
