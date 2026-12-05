package com.demoutility.account.web;

import com.demoutility.account.cis.CisClient;
import com.demoutility.account.cis.CisClient.Read;
import com.demoutility.account.cis.CisClient.Relayed;
import com.demoutility.account.cis.CisUnavailable;
import com.demoutility.account.requests.OpenRequests;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's billing reads and the address check (account-api.openapi.yaml). Every read acts on
 * the account from {@link CurrentAccount}; no operation takes an account from the request. Nothing
 * here logs a request or a response (class 4).
 */
@RestController
@RequestMapping("/api")
public class AccountController {

    private final CurrentAccount account;
    private final CisClient cis;
    private final OpenRequests requests;

    public AccountController(CurrentAccount account, CisClient cis, OpenRequests requests) {
        this.account = account;
        this.cis = cis;
        this.requests = requests;
    }

    /** The CIS's BillingSummary, passed through, plus the request half (AccountSummary). */
    @GetMapping("/account/summary")
    public JsonNode summary(@AuthenticationPrincipal Jwt jwt) {
        String id = account.of(jwt);
        if (!(cis.account(id, Read.SUMMARY) instanceof ObjectNode summary)) {
            throw new CisUnavailable("summary is not an object");
        }
        OpenRequests.Open open = requests.of(id);
        summary.put("openRequestCount", open.count());
        if (open.newestId() == null) {
            summary.putNull("newestOpenRequest");
        } else {
            summary.putObject("newestOpenRequest").put("id", open.newestId()).put("type", open.newestType());
        }
        return summary;
    }

    @GetMapping("/account/statements")
    public JsonNode statements(@AuthenticationPrincipal Jwt jwt) {
        return cis.account(account.of(jwt), Read.STATEMENTS);
    }

    @GetMapping("/account/payments")
    public JsonNode payments(@AuthenticationPrincipal Jwt jwt) {
        return cis.account(account.of(jwt), Read.PAYMENTS);
    }

    @GetMapping("/account/service-addresses")
    public JsonNode serviceAddresses(@AuthenticationPrincipal Jwt jwt) {
        return cis.account(account.of(jwt), Read.SERVICE_ADDRESSES);
    }

    /**
     * Forwarded unparsed: the CIS validates (its 422 is the contract's, with pointers and fixed
     * messages) and answers; this service never parses, validates or logs the address. The account
     * check still runs (SecurityConfig), though the body carries no account.
     */
    @PostMapping("/addresses/check")
    public ResponseEntity<JsonNode> checkAddress(@RequestBody(required = false) String body) {
        Relayed answer = cis.checkAddress(body);
        if (answer.body() instanceof ObjectNode problem && answer.status() != 200) {
            // The CIS's `instance` names its internal route: never shown to a customer (found driving NIS-15).
            problem.remove("instance");
        }
        return ResponseEntity.status(answer.status())
                .contentType(answer.status() == 200 ? MediaType.APPLICATION_JSON : MediaType.APPLICATION_PROBLEM_JSON)
                .body(answer.body());
    }
}
