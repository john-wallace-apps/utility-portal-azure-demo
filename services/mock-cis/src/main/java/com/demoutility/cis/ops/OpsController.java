package com.demoutility.cis.ops;

import com.demoutility.cis.web.FieldError;
import com.demoutility.cis.web.NotFound;
import com.demoutility.cis.web.Rejected;
import com.demoutility.cis.workqueue.OpsSettings;
import com.demoutility.cis.workqueue.WorkQueue;
import com.demoutility.cis.workqueue.WorkQueue.AlreadyDecided;
import com.demoutility.cis.workqueue.WorkQueue.Decided;
import com.demoutility.cis.workqueue.WorkQueue.Decision;
import com.demoutility.cis.workqueue.WorkQueue.Item;
import com.demoutility.contracts.events.Enums.ConfirmedBy;
import com.demoutility.contracts.events.Enums.RejectReasonCode;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The ops console's work queue and settings (account-api.openapi.yaml, tag ops). Role ops-admin is
 * enforced for every /api path by SecurityConfig (NIS-16), before any of this runs.
 *
 * <p>Class 4: the clerk's reasonText and the request bodies are never logged or echoed in an error; 422
 * messages are fixed text at a pointer.
 */
@RestController
@RequestMapping("/api/ops")
public class OpsController {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    private static final Set<String> STATUSES = Set.of("PENDING", "CONFIRMED", "REJECTED");

    private final WorkQueue queue;
    private final OpsSettings settings;
    private final Clock clock;

    public OpsController(WorkQueue queue, OpsSettings settings, Clock clock) {
        this.queue = queue;
        this.settings = settings;
        this.clock = clock;
    }

    @GetMapping("/work-queue")
    public ResponseEntity<Object> workQueue(@RequestParam(required = false) String status,
            @RequestParam(required = false) String limit) {
        String s = status == null ? "PENDING" : status;
        if (!STATUSES.contains(s)) {
            return badRequest("Unknown status.");
        }
        return ResponseEntity.ok(queue.list(s, limit(limit)).stream().map(OpsController::body).toList());
    }

    @PostMapping("/work-queue/{requestId}/confirm")
    public ResponseEntity<Object> confirm(@PathVariable String requestId) {
        return decided(queue.confirm(requestId, ConfirmedBy.CLERK, clock.instant()));
    }

    @PostMapping("/work-queue/{requestId}/reject")
    public ResponseEntity<Object> reject(@PathVariable String requestId, @RequestBody(required = false) JsonNode body) {
        List<FieldError> errors = new ArrayList<>();
        JsonNode code = body == null ? null : body.get("reasonCode");
        JsonNode text = body == null ? null : body.get("reasonText");
        RejectReasonCode reason = null;
        if (body == null || !body.isObject()) {
            throw new Rejected(List.of(new FieldError("", "the body must be a JSON object")));
        }
        if (code == null || !code.isTextual()) {
            errors.add(new FieldError("/reasonCode", "Choose a reason."));
        } else {
            try {
                reason = RejectReasonCode.valueOf(code.textValue());
            } catch (IllegalArgumentException e) {
                errors.add(new FieldError("/reasonCode", "Choose a reason from the list."));
            }
        }
        if (text == null || !text.isTextual() || text.textValue().isBlank()) {
            errors.add(new FieldError("/reasonText", "Enter the reason for the customer."));
        } else if (text.textValue().length() > 500) {
            errors.add(new FieldError("/reasonText", "Use 500 characters or fewer."));
        }
        if (!errors.isEmpty()) {
            throw new Rejected(errors);
        }
        return decided(queue.reject(requestId, reason, text.textValue(), clock.instant()));
    }

    @GetMapping("/settings")
    public OpsSettings.Values getSettings() {
        return settings.get();
    }

    @PutMapping("/settings")
    public OpsSettings.Values putSettings(@RequestBody(required = false) JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new Rejected(List.of(new FieldError("", "the body must be a JSON object")));
        }
        List<FieldError> errors = new ArrayList<>();
        JsonNode auto = body.get("autoConfirm");
        JsonNode delay = body.get("autoConfirmDelaySeconds");
        if (auto == null || !auto.isBoolean()) {
            errors.add(new FieldError("/autoConfirm", "must be true or false"));
        }
        if (delay == null || !delay.isIntegralNumber() || !delay.canConvertToInt() || delay.intValue() < 0
                || delay.intValue() > 600) {
            errors.add(new FieldError("/autoConfirmDelaySeconds", "must be a whole number of seconds from 0 to 600"));
        }
        if (!errors.isEmpty()) {
            throw new Rejected(errors);
        }
        return settings.put(new OpsSettings.Values(auto.booleanValue(), delay.intValue()));
    }

    /** The contract's limit (1-50, default 20). Out of range is clamped: there is no 400 on the ops reads. */
    static int limit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            return Math.max(1, Math.min(MAX_LIMIT, Integer.parseInt(raw.trim())));
        } catch (NumberFormatException e) {
            return DEFAULT_LIMIT;
        }
    }

    private static ResponseEntity<Object> decided(Decision d) {
        return switch (d) {
            case Decided ok -> ResponseEntity.ok(body(ok.item()));
            case AlreadyDecided a -> {
                ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                        "This request was already confirmed or rejected.");
                p.setType(URI.create("https://demoutility.example/problems/already-decided"));
                p.setTitle("Already handled");
                yield ResponseEntity.status(HttpStatus.CONFLICT).body(p);
            }
            case WorkQueue.Unknown u -> throw new NotFound();
        };
    }

    private static ResponseEntity<Object> badRequest(String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        p.setType(URI.create("https://demoutility.example/problems/bad-request"));
        return ResponseEntity.badRequest().body(p);
    }

    /** The contract's WorkItem. decidedBy is AUTO or CLERK, never a name. */
    static Map<String, Object> body(Item i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("requestId", i.requestId());
        m.put("accountId", i.accountId());
        m.put("type", i.type().name());
        m.put("status", i.status());
        m.put("submittedAt", i.submittedAt().toString());
        m.put("receivedAt", i.receivedAt().toString());
        m.put("decidedAt", i.decidedAt() == null ? null : i.decidedAt().toString());
        m.put("decidedBy", i.decidedBy());
        m.put("cisOrderNumber", i.cisOrderNumber());
        if ("REJECTED".equals(i.status()) && i.reasonCode() != null) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("reasonCode", i.reasonCode());
            r.put("reasonText", i.reasonText());
            r.put("at", i.decidedAt().toString());
            m.put("rejection", r);
        } else {
            m.put("rejection", null);
        }
        m.put("details", i.details());
        return m;
    }
}
