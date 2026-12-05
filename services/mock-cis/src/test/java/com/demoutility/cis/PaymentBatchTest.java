package com.demoutility.cis;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Class 3 (AC #1, #2, #5, #7, #8): a payment posts once, every row gets exactly one outcome, and a bad
 * batch posts nothing. Rows use the synthetic seed accounts (never the demo account) and fresh ids.
 */
class PaymentBatchTest extends MockCisTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String BATCH = "/internal/payments:batch";
    private static final String ACCOUNT = "0000-5010-10";
    private static final String NO_ACCOUNT = "0000-9981-02";

    private static String freshId() {
        return "T-" + UUID.randomUUID().toString().substring(0, 18).toUpperCase();
    }

    private static String row(String paymentId, String accountId, String amount) {
        return "{\"paymentId\":\"" + paymentId + "\",\"accountId\":\"" + accountId + "\",\"amount\":\"" + amount
                + "\",\"currency\":\"USD\",\"paidOn\":\"2026-12-04\",\"method\":\"BANK_BILL_PAY\"}";
    }

    private static String batch(String runId, List<String> rows) {
        return "{\"runId\":\"" + runId + "\",\"fileName\":\"PAY-TEST.csv\",\"payments\":[" + String.join(",", rows) + "]}";
    }

    private ResponseEntity<String> send(String body) {
        return post(BATCH, service(), body);
    }

    private JsonNode results(ResponseEntity<String> r) throws Exception {
        assertThat(r.getStatusCode()).as(r.getBody()).isEqualTo(HttpStatus.OK);
        CONTRACT.assertConforms("POST", "/payments:batch", 200, r.getBody());
        return JSON.readTree(r.getBody()).get("results");
    }

    private static int ledgerRows(String paymentId) throws Exception {
        return Integer.parseInt(sql("SELECT count(*) FROM payment WHERE payment_id = '" + paymentId + "'"));
    }

    private void assertNothingPosted(ResponseEntity<String> r, List<String> ids, String... pointers) throws Exception {
        assertThat(r.getStatusCode()).as(r.getBody()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        CONTRACT.assertConforms("POST", "/payments:batch", 422, r.getBody());
        assertThat(JSON.readTree(r.getBody()).get("errors").findValuesAsText("pointer")).containsExactlyInAnyOrder(pointers);
        for (String id : ids) {
            assertThat(ledgerRows(id)).as("nothing posted for %s", id).isZero();
        }
    }

    /** AC #1: the same batch twice posts each payment once; the second call is DUPLICATE for every row. */
    @Test
    void theSameBatchTwicePostsEachPaymentOnce() throws Exception {
        String run = UUID.randomUUID().toString();
        String a = freshId();
        String b = freshId();
        String body = batch(run, List.of(row(a, ACCOUNT, "10.00"), row(b, ACCOUNT, "20.50")));

        JsonNode first = results(send(body));
        assertThat(first.findValuesAsText("outcome")).containsExactly("POSTED", "POSTED");
        assertThat(first.get(0).get("postedAt").isNull()).isFalse();

        JsonNode second = results(send(body));
        assertThat(second.findValuesAsText("outcome")).containsExactly("DUPLICATE", "DUPLICATE");
        String today = LocalDate.now(ZoneId.of("America/New_York")).toString();
        for (JsonNode r : second) {
            assertThat(r.get("postedAt").isNull()).isTrue();
            assertThat(r.at("/original/runId").asText()).isEqualTo(run);
            assertThat(r.at("/original/postedOn").asText()).isEqualTo(today);
        }
        assertThat(ledgerRows(a)).isEqualTo(1);
        assertThat(ledgerRows(b)).isEqualTo(1);
    }

    /** AC #5: one result per row, in request order, each of the three outcomes. */
    @Test
    void everyRowGetsExactlyOneOutcomeInOrder() throws Exception {
        String fresh = freshId();
        String lost = freshId();
        JsonNode r = results(send(batch(UUID.randomUUID().toString(), List.of(
                row(fresh, ACCOUNT, "5.00"),
                row("BANK-20261203-000877", "0000-4410-77", "120.00"),
                row(lost, NO_ACCOUNT, "7.00")))));
        assertThat(r.findValuesAsText("paymentId")).containsExactly(fresh, "BANK-20261203-000877", lost);
        assertThat(r.findValuesAsText("outcome")).containsExactly("POSTED", "DUPLICATE", "ACCOUNT_NOT_FOUND");
        assertThat(r.get(1).at("/original/runId").asText()).isEqualTo("00000000-0000-4000-8000-000000001203");
        assertThat(r.get(1).at("/original/postedOn").asText()).isEqualTo("2026-12-03");
        assertThat(r.get(2).get("original").isNull()).isTrue();
        assertThat(ledgerRows(lost)).isZero();
    }

    /** A seeded payment posted without a run: DUPLICATE with a null original runId. */
    @Test
    void aDuplicateOfRunlessHistoryHasANullRunId() throws Exception {
        JsonNode r = results(send(batch(UUID.randomUUID().toString(),
                List.of(row("BANK-20261002-000117", "0000-1234-56", "58.12")))));
        assertThat(r.get(0).get("outcome").asText()).isEqualTo("DUPLICATE");
        assertThat(r.get(0).at("/original/runId").isNull()).isTrue();
        assertThat(r.get(0).at("/original/postedOn").asText()).isEqualTo("2026-10-02");
    }

    /** Precedence: a paymentId already in the ledger is DUPLICATE even when its account is unknown. */
    @Test
    void anExistingPaymentIdWinsOverAnUnknownAccount() throws Exception {
        JsonNode r = results(send(batch(UUID.randomUUID().toString(),
                List.of(row("BANK-20261203-000877", NO_ACCOUNT, "120.00")))));
        assertThat(r.get(0).get("outcome").asText()).isEqualTo("DUPLICATE");
    }

    /** The outcome mapping names these constraints: if a migration renames them, this fails first. */
    @Test
    void theLedgerConstraintsHaveTheNamesTheBatchMaps() throws Exception {
        assertThat(sql("SELECT string_agg(conname || ':' || contype::text, ',' ORDER BY conname) FROM pg_constraint"
                + " WHERE conrelid = 'cis.payment'::regclass AND contype IN ('p', 'f')"))
                .isEqualTo("payment_account_id_fkey:f,payment_pkey:p");
    }

    /**
     * AC #2: a failure mid-batch leaves no half-posted row, and the resend completes the batch with one
     * ledger row per payment. The failure is a trigger on one paymentId, so no test hook is in the code.
     */
    @Test
    void aFailureMidBatchThenAResendPostsEveryRowOnce() throws Exception {
        String run = UUID.randomUUID().toString();
        String first = freshId();
        String poisoned = freshId();
        String last = freshId();
        String body = batch(run, List.of(row(first, ACCOUNT, "1.00"), row(poisoned, ACCOUNT, "2.00"), row(last, ACCOUNT, "3.00")));
        exec("CREATE FUNCTION fail_once() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN"
                + " RAISE EXCEPTION 'injected failure'; END $$");
        exec("CREATE TRIGGER fail_once BEFORE INSERT ON payment FOR EACH ROW WHEN (NEW.payment_id = '"
                + poisoned + "') EXECUTE FUNCTION fail_once()");
        try {
            ResponseEntity<String> failed = send(body);
            assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(failed.getBody()).doesNotContain("injected failure");
            assertThat(List.of(ledgerRows(first), ledgerRows(poisoned), ledgerRows(last))).containsExactly(1, 0, 0);
        } finally {
            exec("DROP TRIGGER fail_once ON payment");
            exec("DROP FUNCTION fail_once()");
        }
        JsonNode resent = results(send(body));
        assertThat(resent.findValuesAsText("outcome")).containsExactly("DUPLICATE", "POSTED", "POSTED");
        assertThat(resent.get(0).at("/original/runId").asText()).isEqualTo(run);
        assertThat(List.of(ledgerRows(first), ledgerRows(poisoned), ledgerRows(last))).containsExactly(1, 1, 1);
    }

    @Test
    void moreThan500RowsIs422AndNothingPosted() throws Exception {
        List<String> ids = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < 501; i++) {
            String id = freshId();
            ids.add(id);
            rows.add(row(id, ACCOUNT, "1.00"));
        }
        assertNothingPosted(send(batch(UUID.randomUUID().toString(), rows)), ids, "/payments");
    }

    @Test
    void anEmptyBatchIs422() throws Exception {
        assertNothingPosted(send(batch(UUID.randomUUID().toString(), List.of())), List.of(), "/payments");
    }

    /** AC #7: a non-positive amount anywhere refuses the whole batch. */
    @Test
    void aNonPositiveAmountIs422AndNothingPosted() throws Exception {
        String good = freshId();
        String zero = freshId();
        String negative = freshId();
        assertNothingPosted(send(batch(UUID.randomUUID().toString(),
                        List.of(row(good, ACCOUNT, "9.00"), row(zero, ACCOUNT, "0.00"), row(negative, ACCOUNT, "-4.00")))),
                List.of(good, zero, negative), "/payments/1/amount", "/payments/2/amount");
    }

    /** AC #7: the same paymentId twice in one request refuses the whole batch. */
    @Test
    void aRepeatedPaymentIdIs422AndNothingPosted() throws Exception {
        String id = freshId();
        String other = freshId();
        assertNothingPosted(send(batch(UUID.randomUUID().toString(),
                        List.of(row(id, ACCOUNT, "1.00"), row(other, ACCOUNT, "2.00"), row(id, ACCOUNT, "1.00")))),
                List.of(id, other), "/payments/2/paymentId");
    }

    /**
     * A row the ledger cannot hold is refused up front, never a mid-batch 5xx on every resend (review F1:
     * numeric(12,2) overflow, a control character in fileName, a date outside the business range).
     */
    @Test
    void aRowTheLedgerCannotHoldIs422AndNothingPosted() throws Exception {
        String a = freshId();
        String b = freshId();
        assertNothingPosted(send(batch(UUID.randomUUID().toString(),
                        List.of(row(a, ACCOUNT, "1.00"), row(b, ACCOUNT, "12345678901.00")))),
                List.of(a, b), "/payments/1/amount");
        assertNothingPosted(send(batch(UUID.randomUUID().toString(),
                        List.of(row(a, ACCOUNT, "1.00").replace("2026-12-04", "+10000-01-01")))),
                List.of(a), "/payments/0/paidOn");
        assertNothingPosted(send("{\"runId\":\"" + UUID.randomUUID() + "\",\"fileName\":\"PAY\\u0000.csv\",\"payments\":["
                + row(a, ACCOUNT, "1.00") + "]}"), List.of(a), "/fileName");
    }

    /** AC #8: a non-uuid runId is 422, never 500. */
    @Test
    void aNonUuidRunIdIs422() throws Exception {
        String id = freshId();
        assertNothingPosted(send(batch("run-42", List.of(row(id, ACCOUNT, "1.00")))), List.of(id), "/runId");
    }

    @Test
    void aMalformedRowIs422AndNothingPosted() throws Exception {
        String good = freshId();
        String body = "{\"runId\":\"" + UUID.randomUUID() + "\",\"fileName\":\"PAY-TEST.csv\",\"payments\":["
                + row(good, ACCOUNT, "1.00") + ","
                + "{\"paymentId\":\"lower-case\",\"accountId\":\"12\",\"amount\":\"1.5\",\"currency\":\"EUR\","
                + "\"paidOn\":\"2026-12-04\",\"method\":\"LOCKBOX\"}]}";
        assertNothingPosted(send(body), List.of(good),
                "/payments/1/paymentId", "/payments/1/accountId", "/payments/1/amount", "/payments/1/currency");
    }

    @Test
    void aWrongTypeOrUnknownMethodIs422AtItsPointer() throws Exception {
        String id = freshId();
        String body = batch(UUID.randomUUID().toString(), List.of(row(id, ACCOUNT, "1.00").replace("BANK_BILL_PAY", "CASH")));
        assertNothingPosted(send(body), List.of(id), "/payments/0/method");
        String badDate = batch(UUID.randomUUID().toString(), List.of(row(id, ACCOUNT, "1.00").replace("2026-12-04", "2026-13-45")));
        assertNothingPosted(send(badDate), List.of(id), "/payments/0/paidOn");
    }
}
