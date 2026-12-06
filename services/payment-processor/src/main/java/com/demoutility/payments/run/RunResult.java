package com.demoutility.payments.run;

import java.util.UUID;

/** How one call to {@link PaymentRunService#process} ended, and the job's exit code for it. */
public record RunResult(Kind kind, UUID runId, String status, int total, int posted, int quarantined) {

    public enum Kind {
        /** The run finished now: POSTED, NEEDS_REVIEW or REJECTED. Exit 0. */
        FINISHED(0),
        /** The file name is already a finished run: nothing was read or sent. Exit 0. */
        DUPLICATE_RUN(0),
        /** The file name breaks payment-file.md: no run row was created. Exit 1. */
        BAD_FILE_NAME(1),
        /** A RUNNING run of the same name has different bytes: refused, nothing sent. Exit 1. */
        CHANGED_FILE(1),
        /** The CIS refused or failed: the run stays RUNNING; re-run the same file to finish it. Exit 1. */
        UNFINISHED(1);

        public final int exitCode;

        Kind(int exitCode) {
            this.exitCode = exitCode;
        }
    }
}
