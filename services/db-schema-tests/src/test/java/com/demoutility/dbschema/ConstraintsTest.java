package com.demoutility.dbschema;

import static com.demoutility.dbschema.SchemaDatabase.assertRefused;
import static com.demoutility.dbschema.SchemaDatabase.inRolledBackTx;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The constraints that guard money and de-duplication (never-exempt class 3) and the API enums.
 * Each runs as the owning login, against the seeded data, in a rolled-back transaction.
 * Guards proven by deletion: see the card.
 */
class ConstraintsTest {

    private static final String UNIQUE = "23505";
    private static final String CHECK = "23514";
    private static final String FK = "23503";

    private static final String RUN = """
            INSERT INTO payment_run (run_id, file_name, received_at, finished_at, status, status_reason,
                                     rows_total, rows_posted, rows_quarantined, amount_posted)
            VALUES (gen_random_uuid(), 'PAY-29991231.csv', now(), %s, '%s', %s, %s, %s, %s, %s)""";

    @BeforeAll
    static void prepare() throws Exception {
        SchemaDatabase.ensurePrepared();
    }

    // ---- cis.payment: a payment id posts once ----

    @Test
    void aPaymentIdPostsOnce() {
        assertRefused("cis_svc", """
                INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name)
                VALUES ('BANK-20261202-000117', '0000-1234-56', 96.20, '2026-12-01', 'BANK_BILL_PAY', 'PAY-20261204.csv')""",
                UNIQUE);
    }

    @Test
    void aPaymentNeedsAKnownAccount() {
        assertRefused("cis_svc", """
                INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name)
                VALUES ('BANK-29991231-000001', '0000-9981-02', 54.10, '2026-12-03', 'BANK_BILL_PAY', 'PAY-20261204.csv')""",
                FK);
    }

    @Test
    void aPaymentAmountIsPositive() {
        assertRefused("cis_svc", """
                INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name)
                VALUES ('BANK-29991231-000002', '0000-1234-56', 0, '2026-12-03', 'BANK_BILL_PAY', 'PAY-20261204.csv')""",
                CHECK);
    }

    // ---- payment_ops.payment_run: no row lost without an outcome ----

    @Test
    void aFinishedRunAccountsForEveryRow() {
        assertRefused("payment_svc", RUN.formatted("now()", "NEEDS_REVIEW", "NULL", 1845, 1842, 2, 100), CHECK);
    }

    @Test
    void aPostedRunHasItsCounts() {
        assertRefused("payment_svc", RUN.formatted("now()", "POSTED", "NULL", "NULL", 0, "NULL", 0), CHECK);
    }

    /** rowsPosted and postedAmount are never null in the API, so never null here. */
    @Test
    void postedCountAndAmountAreNeverNull() {
        assertRefused("payment_svc", RUN.formatted("NULL", "RUNNING", "NULL", "NULL", "NULL", "NULL", 0), "23502");
        assertRefused("payment_svc", RUN.formatted("NULL", "RUNNING", "NULL", "NULL", 0, "NULL", "NULL"), "23502");
    }

    @Test
    void aPostedRunHasNoQuarantinedRows() {
        assertRefused("payment_svc", RUN.formatted("now()", "POSTED", "NULL", 3, 2, 1, 10), CHECK);
    }

    @Test
    void aRunningRunIsNotFinished() {
        assertRefused("payment_svc", RUN.formatted("now()", "RUNNING", "NULL", "NULL", 0, "NULL", 0), CHECK);
    }

    @Test
    void aFinishedRunIsNotRunning() {
        assertRefused("payment_svc", RUN.formatted("NULL", "POSTED", "NULL", 1, 1, 0, 10), CHECK);
    }

    @Test
    void aRejectedRunSaysWhy() {
        assertRefused("payment_svc", RUN.formatted("now()", "REJECTED", "NULL", "NULL", 0, "NULL", 0), CHECK);
    }

    @Test
    void validRunsAreAccepted() {
        assertThatCode(() -> inRolledBackTx("payment_svc",
                RUN.formatted("NULL", "RUNNING", "NULL", "NULL", 0, "NULL", 0)))
                .doesNotThrowAnyException();
        assertThatCode(() -> inRolledBackTx("payment_svc",
                RUN.formatted("now()", "REJECTED", "'BAD_HEADER'", "NULL", 0, "NULL", 0)))
                .doesNotThrowAnyException();
        assertThatCode(() -> inRolledBackTx("payment_svc",
                RUN.formatted("now()", "NEEDS_REVIEW", "NULL", 1845, 1842, 3, "171306.18")))
                .doesNotThrowAnyException();
    }

    @Test
    void aFileIsRunOnce() {
        assertRefused("payment_svc", """
                INSERT INTO payment_run (run_id, file_name, received_at, status)
                VALUES (gen_random_uuid(), 'PAY-20261202.csv', now(), 'RUNNING')""", UNIQUE);
    }

    @Test
    void aQuarantinedRowNamesAKnownReason() {
        assertRefused("payment_svc", """
                INSERT INTO quarantined_row (run_id, row_number, raw, reason_code, reason_text)
                VALUES ('00000000-0000-4000-8000-000000001202', 1, 'x', 'WHATEVER', 'x')""", CHECK);
    }

    // ---- cis.work_item: the API's decidedBy enum ----

    @Test
    void decidedByIsAutoOrClerkNeverAPerson() {
        assertRefused("cis_svc", """
                INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at,
                                       decided_at, decided_by)
                VALUES ('SR-99999', '0000-1234-56', 'MOVE', '{}', now(), 'CONFIRMED', now(), now(), 'jdoe')""", CHECK);
    }

    @Test
    void aDecidedItemSaysWhoDecided() {
        assertRefused("cis_svc", """
                INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at,
                                       decided_at, decided_by)
                VALUES ('SR-99999', '0000-1234-56', 'MOVE', '{}', now(), 'CONFIRMED', now(), now(), NULL)""", CHECK);
    }

    // ---- account: idempotent submits, the API's enums ----

    private static final String REQUEST = """
            INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key)
            VALUES ('%s', '0000-1234-56', 'MOVE', '%s', '{}', 'corr-test', '%s')""";

    @Test
    void aRetriedSubmitDoesNotCreateASecondRequest() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "SUBMITTED", "seed-sr-10311"), UNIQUE);
    }

    @Test
    void aRequestStatusIsOneOfTheApiEnum() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "PENDING", "k-1"), CHECK);
    }

    @Test
    void aRejectedRequestSaysWhyAndOnlyThen() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "REJECTED", "k-2"), CHECK);
        assertRefused("account_svc", """
                INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key,
                                             reject_reason_code, reject_reason_text)
                VALUES ('SR-99999', '0000-1234-56', 'MOVE', 'CONFIRMED', '{}', 'c', 'k-3', 'ADDRESS_NOT_SERVICEABLE', 'x')""",
                CHECK);
    }

    @Test
    void aTimelineStepIsRecordedOnce() {
        assertRefused("account_svc",
                "INSERT INTO service_request_step (request_id, step, at) VALUES ('SR-10311', 'CONFIRMED', now())", UNIQUE);
    }

    @Test
    void anEventIsProcessedOncePerConsumer() {
        assertRefused("account_svc", """
                INSERT INTO processed_event (consumer, event_id)
                VALUES ('c', '11111111-1111-4111-8111-111111111111'), ('c', '11111111-1111-4111-8111-111111111111')""",
                UNIQUE);
    }

    @Test
    void theNextRequestGetsTheDesignsId() throws Exception {
        org.assertj.core.api.Assertions.assertThat(
                SchemaDatabase.queryOne("account_svc", "SELECT last_value || ',' || is_called FROM service_request_number"))
                .isEqualTo("10482,false");
    }
}
