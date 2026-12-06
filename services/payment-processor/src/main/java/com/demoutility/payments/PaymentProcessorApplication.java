package com.demoutility.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Runs the payment job once and exits with its code (PaymentFileJob). */
@SpringBootApplication
public class PaymentProcessorApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(PaymentProcessorApplication.class, args)));
    }
}
