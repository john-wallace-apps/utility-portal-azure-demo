package com.demoutility.dbschema;

import static com.demoutility.dbschema.SchemaFixture.assertRefused;
import static com.demoutility.dbschema.SchemaFixture.inRolledBackTx;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.util.ArrayList;
import java.util.List;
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
    private static final String NOT_NULL = "23502";
    private static final String COUNTS = "payment_run_counts";
    private static final String STATUS_REASON = "payment_run_status_reason";
    private static final String REJECTION = "service_request_rejection";

    private static final String RUN = """
            INSERT INTO payment_run (run_id, file_name, received_at, started_at, finished_at, status, status_reason,
                                     rows_total, rows_posted, rows_quarantined, amount_posted)
            VALUES (gen_random_uuid(), 'PAY-29991231.csv', now(), now(), %s, '%s', %s, %s, %s, %s, %s)""";

    @BeforeAll
    static void prepare() throws Exception {
        SchemaFixture.ensurePrepared();
    }

    // ---- cis.payment: a payment id posts once ----

    @Test
    void aPaymentIdPostsOnce() {
        assertRefused("cis_svc", """
                INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name)
                VALUES ('BANK-20261202-000117', '0000-1234-56', 96.20, '2026-12-01', 'BANK_BILL_PAY', 'PAY-20261204.csv')""",
                UNIQUE, "payment_pkey");
    }

    @Test
    void aPaymentNeedsAKnownAccount() {
        assertRefused("cis_svc", """
                INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name)
                VALUES ('BANK-29991231-000001', '0000-9981-02', 54.10, '2026-12-03', 'BANK_BILL_PAY', 'PAY-20261204.csv')""",
                FK, "payment_account_id_fkey");
    }

    @Test
    void aPaymentAmountIsPositive() {
        assertRefused("cis_svc", """
                INSERT INTO payment (payment_id, account_id, amount, paid_on, method, file_name)
                VALUES ('BANK-29991231-000002', '0000-1234-56', 0, '2026-12-03', 'BANK_BILL_PAY', 'PAY-20261204.csv')""",
                CHECK, "payment_amount_check");
    }

    // ---- payment_ops.payment_run: no row lost without an outcome ----

    @Test
    void aFinishedRunAccountsForEveryRow() {
        assertRefused("payment_svc", RUN.formatted("now()", "NEEDS_REVIEW", "NULL", 1845, 1842, 2, 100), CHECK, COUNTS);
    }

    @Test
    void aPostedRunHasItsCounts() {
        assertRefused("payment_svc", RUN.formatted("now()", "POSTED", "NULL", "NULL", 0, "NULL", 0), CHECK, COUNTS);
    }

    /** rowsPosted and postedAmount are never null in the API, so never null here. */
    @Test
    void postedCountAndAmountAreNeverNull() {
        assertRefused("payment_svc", RUN.formatted("NULL", "RUNNING", "NULL", "NULL", "NULL", "NULL", 0), NOT_NULL, "rows_posted");
        assertRefused("payment_svc", RUN.formatted("NULL", "RUNNING", "NULL", "NULL", 0, "NULL", "NULL"), NOT_NULL, "amount_posted");
    }

    @Test
    void aPostedRunHasNoQuarantinedRows() {
        assertRefused("payment_svc", RUN.formatted("now()", "POSTED", "NULL", 3, 2, 1, 10), CHECK, COUNTS);
    }

    @Test
    void aRunningRunIsNotFinished() {
        assertRefused("payment_svc", RUN.formatted("now()", "RUNNING", "NULL", "NULL", 0, "NULL", 0), CHECK, "payment_run_finished");
    }

    @Test
    void aFinishedRunIsNotRunning() {
        assertRefused("payment_svc", RUN.formatted("NULL", "POSTED", "NULL", 1, 1, 0, 10), CHECK, "payment_run_finished");
    }

    @Test
    void aRejectedRunSaysWhy() {
        assertRefused("payment_svc", RUN.formatted("now()", "REJECTED", "NULL", "NULL", 0, "NULL", 0), CHECK, STATUS_REASON);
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
                INSERT INTO payment_run (run_id, file_name, received_at, started_at, status)
                VALUES (gen_random_uuid(), 'PAY-20261202.csv', now(), now(), 'RUNNING')""", UNIQUE, "payment_run_file_name_key");
    }

    @Test
    void aQuarantinedRowNamesAKnownReason() {
        assertRefused("payment_svc", """
                INSERT INTO quarantined_row (run_id, row_number, raw, reason_code)
                VALUES ('00000000-0000-4000-8000-000000001202', 1, 'x', 'WHATEVER')""", CHECK,
                "quarantined_row_reason_code_check");
    }

    // ---- cis.work_item: the API's decidedBy enum ----

    @Test
    void decidedByIsAutoOrClerkNeverAPerson() {
        assertRefused("cis_svc", """
                INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at,
                                       decided_at, decided_by, cis_order_number)
                VALUES ('SR-99999', '0000-1234-56', 'MOVE', '{}', now(), 'CONFIRMED', now(), now(), 'jdoe', 'CIS-1')""",
                CHECK, "work_item_decided_by_check");
    }

    @Test
    void aDecidedItemSaysWhoDecided() {
        assertRefused("cis_svc", """
                INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at,
                                       decided_at, decided_by, cis_order_number)
                VALUES ('SR-99999', '0000-1234-56', 'MOVE', '{}', now(), 'CONFIRMED', now(), now(), NULL, 'CIS-1')""",
                CHECK, "work_item_decided");
    }

    // ---- account: idempotent submits, the API's enums ----

    private static final String REQUEST = """
            INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key)
            VALUES ('%s', '0000-1234-56', 'MOVE', '%s', '{}', '%s', '%s')""";

    /** A conforming correlationId (32 hex), so a refusal is never the correlation check's. */
    private static final String CORR = "0123456789abcdef0123456789abcdef";

    @Test
    void aRetriedSubmitDoesNotCreateASecondRequest() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "SUBMITTED", CORR, "seed-sr-10311"), UNIQUE,
                "service_request_idempotency");
    }

    @Test
    void aRequestStatusIsOneOfTheApiEnum() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "PENDING", CORR, "k-1"), CHECK, "service_request_status_check");
    }

    @Test
    void aRejectedRequestSaysWhyAndOnlyThen() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "REJECTED", CORR, "k-2"), CHECK, REJECTION);
        assertRefused("account_svc", """
                INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key,
                                             reject_reason_code, reject_reason_text)
                VALUES ('SR-99999', '0000-1234-56', 'MOVE', 'CONFIRMED', '{}', '%s', 'k-3', 'ADDRESS_NOT_SERVICEABLE', 'x')"""
                .formatted(CORR), CHECK, REJECTION);
        // The second clause (NIS-6 F6): a code with no text, or text with no code, even when REJECTED.
        assertRefused("account_svc", REJECTED_REQUEST.formatted(CORR, "'ADDRESS_NOT_SERVICEABLE'", "NULL"), CHECK, REJECTION);
        assertRefused("account_svc", REJECTED_REQUEST.formatted(CORR, "NULL", "'x'"), CHECK, REJECTION);
    }

    @Test
    void aTimelineStepIsRecordedOnce() {
        assertRefused("account_svc",
                "INSERT INTO service_request_step (request_id, step, at) VALUES ('SR-10311', 'CONFIRMED', now())", UNIQUE,
                "service_request_step_once");
    }

    @Test
    void anEventIsProcessedOncePerConsumer() {
        assertRefused("account_svc", """
                INSERT INTO processed_event (consumer, event_id)
                VALUES ('c', '11111111-1111-4111-8111-111111111111'), ('c', '11111111-1111-4111-8111-111111111111')""",
                UNIQUE, "processed_event_pkey");
    }

    @Test
    void theNextRequestGetsTheDesignsId() throws Exception {
        org.assertj.core.api.Assertions.assertThat(
                SchemaFixture.queryOne("account_svc", "SELECT last_value || ',' || is_called FROM service_request_number"))
                .isEqualTo("10482,false");
    }

    // ---- NIS-37: the API's PaymentRun (startedAt required; statusReason [BAD_HEADER, null] exactly when REJECTED) ----

    @Test
    void aRunHasAStartTime() {
        assertRefused("payment_svc", """
                INSERT INTO payment_run (run_id, file_name, received_at, status)
                VALUES (gen_random_uuid(), 'PAY-29991231.csv', now(), 'RUNNING')""", NOT_NULL, "started_at");
    }

    @Test
    void aStatusReasonIsKnownAndOnlyOnARejectedRun() {
        assertRefused("payment_svc", RUN.formatted("now()", "REJECTED", "'BAD_ROWS'", "NULL", 0, "NULL", 0), CHECK, STATUS_REASON);
        assertRefused("payment_svc", RUN.formatted("NULL", "RUNNING", "'BAD_HEADER'", "NULL", 0, "NULL", 0), CHECK, STATUS_REASON);
        assertRefused("payment_svc", RUN.formatted("now()", "POSTED", "'BAD_HEADER'", 1, 1, 0, 10), CHECK, STATUS_REASON);
    }

    /**
     * Class 3: the run total holds what the CIS may post. A row is up to numeric(12,2); about 100 such rows
     * overflowed numeric(14,2) after the CIS had posted them, leaving the run RUNNING on every retry.
     */
    @Test
    void theRunTotalHoldsManyMaximumSizeRows() {
        assertThatCode(() -> inRolledBackTx("payment_svc",
                RUN.formatted("now()", "POSTED", "NULL", 1000000, 1000000, 0, "9999999999.99 * 1000000")))
                .doesNotThrowAnyException();
    }

    // ---- NIS-37: account's API enums and shapes ----

    private static final String REJECTED_REQUEST = """
            INSERT INTO service_request (id, account_id, type, status, payload, correlation_id, idempotency_key,
                                         reject_reason_code, reject_reason_text)
            VALUES ('SR-99999', '0000-1234-56', 'MOVE', 'REJECTED', '{}', '%s', 'k-9', %s, %s)""";

    @Test
    void aRejectReasonIsOneOfTheApiEnum() {
        assertRefused("account_svc", REJECTED_REQUEST.formatted(CORR, "'NO_REASON'", "'x'"), CHECK,
                "service_request_reject_reason_code");
    }

    @Test
    void aCorrelationIdIsThirtyTwoHex() {
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "SUBMITTED", "corr-2b81d0e4-5c1a", "k-4"), CHECK,
                "service_request_correlation_id");
        assertRefused("account_svc", REQUEST.formatted("SR-99999", "SUBMITTED", CORR.toUpperCase(), "k-5"), CHECK,
                "service_request_correlation_id");
    }

    @Test
    void aPaymentFeedRowNamesItsFile() {
        assertRefused("account_svc", """
                INSERT INTO activity (account_id, kind, payment_id, amount, occurred_at)
                VALUES ('0000-1234-56', 'PAYMENT', 'BANK-29991231-000003', 10.00, now())""", CHECK, "activity_shape");
    }

    @Test
    void validRequestsAndFeedRowsAreAccepted() {
        assertThatCode(() -> inRolledBackTx("account_svc",
                REJECTED_REQUEST.formatted(CORR, "'DATE_UNAVAILABLE'", "'x'"))).doesNotThrowAnyException();
        assertThatCode(() -> inRolledBackTx("account_svc", """
                INSERT INTO activity (account_id, kind, payment_id, amount, file_name, occurred_at)
                VALUES ('0000-1234-56', 'PAYMENT', 'BANK-29991231-000003', 10.00, 'PAY-29991231.csv', now())"""))
                .doesNotThrowAnyException();
    }

    // ---- NIS-37: cis.work_item, the API's WorkItem (rejection exactly when REJECTED; order number exactly when CONFIRMED) ----

    private static final String ITEM = """
            INSERT INTO work_item (request_id, account_id, type, payload, submitted_at, status, received_at,
                                   decided_at, decided_by, cis_order_number, reason_code, reason_text)
            VALUES ('SR-99999', '0000-1234-56', 'MOVE', '{}', now(), '%s', now(), %s, %s, %s, %s, %s)""";
    private static final String DECIDED = "now()";
    private static final String CLERK = "'CLERK'";

    @Test
    void aWorkItemRejectReasonIsOneOfTheApiEnum() {
        assertRefused("cis_svc", ITEM.formatted("REJECTED", DECIDED, CLERK, "NULL", "'NO_REASON'", "'x'"), CHECK,
                "work_item_reason_code");
    }

    @Test
    void aRejectedWorkItemSaysWhyAndOnlyThen() {
        assertRefused("cis_svc", ITEM.formatted("REJECTED", DECIDED, CLERK, "NULL", "NULL", "NULL"), CHECK, "work_item_rejection");
        assertRefused("cis_svc", ITEM.formatted("REJECTED", DECIDED, CLERK, "NULL", "'OTHER'", "NULL"), CHECK, "work_item_rejection");
        assertRefused("cis_svc", ITEM.formatted("PENDING", "NULL", "NULL", "NULL", "'OTHER'", "'x'"), CHECK, "work_item_rejection");
    }

    @Test
    void anOrderNumberExactlyWhenConfirmed() {
        assertRefused("cis_svc", ITEM.formatted("CONFIRMED", DECIDED, CLERK, "NULL", "NULL", "NULL"), CHECK, "work_item_order_number");
        assertRefused("cis_svc", ITEM.formatted("PENDING", "NULL", "NULL", "'CIS-1'", "NULL", "NULL"), CHECK, "work_item_order_number");
    }

    @Test
    void validWorkItemsAreAccepted() {
        for (String row : new String[] {
                ITEM.formatted("PENDING", "NULL", "NULL", "NULL", "NULL", "NULL"),
                ITEM.formatted("CONFIRMED", DECIDED, "'AUTO'", "'CIS-1'", "NULL", "NULL"),
                ITEM.formatted("REJECTED", DECIDED, CLERK, "NULL", "'ADDRESS_NOT_SERVICEABLE'", "'x'")}) {
            assertThatCode(() -> inRolledBackTx("cis_svc", row)).as(row).doesNotThrowAnyException();
        }
    }

    // ---- NIS-37: the CHECK copies of API enums never fall behind the API (account-api.openapi.yaml is the home) ----

    private static List<String> apiEnum(String pointer) throws Exception {
        JsonNode api = new ObjectMapper(new YAMLFactory())
                .readTree(SchemaFixture.SERVICES.resolveSibling("contracts/account-api.openapi.yaml").toFile());
        List<String> values = new ArrayList<>();
        api.at(pointer).forEach(v -> {
            if (!v.isNull()) {
                values.add(v.asText());
            }
        });
        org.assertj.core.api.Assertions.assertThat(values).as(pointer).isNotEmpty();
        return values;
    }

    /** Every API value is accepted wherever the database holds a copy of the enum; a value the API adds without a migration fails here. */
    @Test
    void everyApiEnumValueIsAccepted() throws Exception {
        for (String code : apiEnum("/components/schemas/RejectReasonCode/enum")) {
            assertThatCode(() -> inRolledBackTx("account_svc", REJECTED_REQUEST.formatted(CORR, "'" + code + "'", "'x'")))
                    .as("service_request %s", code).doesNotThrowAnyException();
            assertThatCode(() -> inRolledBackTx("cis_svc", ITEM.formatted("REJECTED", DECIDED, CLERK, "NULL", "'" + code + "'", "'x'")))
                    .as("work_item %s", code).doesNotThrowAnyException();
        }
        for (String reason : apiEnum("/components/schemas/PaymentRun/properties/statusReason/enum")) {
            assertThatCode(() -> inRolledBackTx("payment_svc", RUN.formatted("now()", "REJECTED", "'" + reason + "'", "NULL", 0, "NULL", 0)))
                    .as("payment_run %s", reason).doesNotThrowAnyException();
        }
    }
}
