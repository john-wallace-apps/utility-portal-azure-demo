package com.demoutility.cis.payments;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** POST /internal/payments:batch. Bodies are never logged (payment path). */
@RestController
public class PaymentBatchController {

    private final PaymentBatchService service;

    public PaymentBatchController(PaymentBatchService service) {
        this.service = service;
    }

    @PostMapping("/internal/payments:batch")
    public PaymentBatch.Response post(@Valid @RequestBody PaymentBatch.Request batch) {
        return service.post(batch);
    }
}
