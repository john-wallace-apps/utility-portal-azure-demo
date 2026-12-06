package com.demoutility.account.activity;

import com.demoutility.account.web.CurrentAccount;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/account/activity?limit= (account-api): newest first; limit 1-50, default 20; else 400. */
@RestController
public class ActivityController {

    private final CurrentAccount account;
    private final Activity activity;

    public ActivityController(CurrentAccount account, Activity activity) {
        this.account = account;
        this.activity = activity;
    }

    @GetMapping("/api/account/activity")
    public ResponseEntity<?> feed(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String limit) {
        Integer n = parse(limit);
        if (n == null) {
            ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "limit must be a whole number from 1 to 50.");
            p.setType(URI.create("https://demoutility.example/problems/bad-request"));
            p.setTitle("Bad request");
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_PROBLEM_JSON).body(p);
        }
        ArrayNode items = activity.feed(account.of(jwt), n);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(items);
    }

    private static Integer parse(String limit) {
        if (limit == null) {
            return 20;
        }
        try {
            int n = Integer.parseInt(limit.trim());
            return n >= 1 && n <= 50 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
