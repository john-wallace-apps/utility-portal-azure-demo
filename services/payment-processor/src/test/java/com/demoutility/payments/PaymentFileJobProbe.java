package com.demoutility.payments;

/** Test access to the job's exit code. */
public final class PaymentFileJobProbe {
    private PaymentFileJobProbe() {}

    public static int exitCode(PaymentFileJob job) {
        return job.getExitCode();
    }
}
