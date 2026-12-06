package com.demoutility.account.web;

import com.demoutility.account.requests.ServiceRequestStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /internal/service-requests/{requestId} (account-internal.openapi.yaml, ADR-008 claim check): the
 * Mock CIS fetches a request's details when it consumes the thin event. SecurityConfig admits only
 * audience account-internal with role account.internal. An unknown id is 404. The response holds
 * addresses and a phone number: never logged, here or by the caller.
 */
@RestController
@RequestMapping("/internal/service-requests")
public class InternalRequestController {

    private final ServiceRequestStore store;
    private final ObjectMapper json;

    public InternalRequestController(ServiceRequestStore store, ObjectMapper json) {
        this.store = store;
        this.json = json;
    }

    @GetMapping("/{requestId}")
    public ResponseEntity<?> details(@PathVariable String requestId) {
        return store.internal(requestId).<ResponseEntity<?>>map(r -> {
            ObjectNode body = json.createObjectNode().put("requestId", r.requestId()).put("accountId", r.accountId());
            body.set("details", r.details());
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
        }).orElseGet(ServiceRequestController::notFound);
    }
}
