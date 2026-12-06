package com.demoutility.account.web;

import com.demoutility.account.requests.NewRequestValidator.FieldError;
import com.demoutility.account.requests.ServiceRequests;
import com.demoutility.account.requests.ServiceRequests.Accepted;
import com.demoutility.account.requests.ServiceRequests.Conflict;
import com.demoutility.account.requests.ServiceRequests.Invalid;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * POST /api/service-requests and GET /api/service-requests/{id} (account-api.openapi.yaml). The account
 * is the token's (CurrentAccount); another account's id, or a malformed one, is 404, never 403. Nothing
 * here logs a request or a response (class 4: the body holds addresses, a phone and notes).
 */
@RestController
@RequestMapping("/api/service-requests")
public class ServiceRequestController {

    private static final Pattern REQUEST_ID = Pattern.compile("^SR-\\d{5,}$");
    private static final Pattern UUID_TEXT =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private final CurrentAccount account;
    private final ServiceRequests requests;

    public ServiceRequestController(CurrentAccount account, ServiceRequests requests) {
        this.account = account;
        this.requests = requests;
    }

    @PostMapping
    public ResponseEntity<?> submit(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestHeader(name = "traceparent", required = false) String traceparent,
            @RequestBody JsonNode body) {
        if (key == null || !UUID_TEXT.matcher(key.trim()).matches()) {
            return problem(HttpStatus.BAD_REQUEST, "bad-request", "Bad request",
                    "Send an Idempotency-Key header holding a UUID.", null);
        }
        return switch (requests.submit(account.of(jwt), UUID.fromString(key.trim()), body, traceparent)) {
            case Accepted a -> ResponseEntity.accepted().contentType(MediaType.APPLICATION_JSON).body(a.request());
            case Conflict c -> problem(HttpStatus.CONFLICT, "idempotency-conflict", "Idempotency key reused",
                    "This request was already submitted with different details.", null);
            case Invalid i -> problem(HttpStatus.UNPROCESSABLE_ENTITY, "validation", "Validation failed",
                    "Some fields need attention.", i.errors());
        };
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        String accountId = account.of(jwt);
        return (REQUEST_ID.matcher(id).matches() ? requests.get(accountId, id) : java.util.Optional.<JsonNode>empty())
                .<ResponseEntity<?>>map(r -> ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(r))
                .orElseGet(ServiceRequestController::notFound);
    }

    static ResponseEntity<Object> notFound() {
        return problem(HttpStatus.NOT_FOUND, "not-found", "Not found", "There is no such request.", null);
    }

    static ResponseEntity<Object> problem(HttpStatus status, String type, String title, String detail,
            List<FieldError> errors) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setType(URI.create("https://demoutility.example/problems/" + type));
        p.setTitle(title);
        if (errors != null) {
            p.setProperty("errors", errors.stream().map(e -> Map.of("pointer", e.pointer(), "message", e.message())).toList());
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(p);
    }
}
