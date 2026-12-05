package com.demoutility.cis.billing;

import com.demoutility.cis.billing.Billing.Address;
import com.demoutility.cis.billing.Billing.Contact;
import com.demoutility.cis.billing.Billing.LastPayment;
import com.demoutility.cis.billing.Billing.Payment;
import com.demoutility.cis.billing.Billing.ServiceAddress;
import com.demoutility.cis.billing.Billing.Statement;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads of schema cis. Every postedOn is the America/New_York business date of posted_at
 * (database.md), computed here in SQL and nowhere else.
 */
@Repository
public class BillingRepository {

    static final String POSTED_ON = "(posted_at AT TIME ZONE 'America/New_York')::date";

    private final JdbcClient db;

    public BillingRepository(JdbcClient db) {
        this.db = db;
    }

    /** The account's status (ACTIVE or CLOSED), or empty when there is no such account. */
    public Optional<String> accountStatus(String accountId) {
        return db.sql("SELECT status FROM customer_account WHERE id = ?").param(accountId).query(String.class).optional();
    }

    /** Running ledger: all statements minus all posted payments (database.md; John, 2026-12-05). */
    public BigDecimal balance(String accountId) {
        return db.sql("""
                SELECT (SELECT coalesce(sum(amount), 0) FROM statement WHERE account_id = :id)
                     - (SELECT coalesce(sum(amount), 0) FROM payment WHERE account_id = :id)""")
                .param("id", accountId).query(BigDecimal.class).single();
    }

    public Optional<LocalDate> newestDueDate(String accountId) {
        return db.sql("SELECT due_date FROM statement WHERE account_id = ? ORDER BY statement_month DESC LIMIT 1")
                .param(accountId).query(LocalDate.class).optional();
    }

    public Optional<LastPayment> lastPayment(String accountId) {
        return db.sql("SELECT amount, " + POSTED_ON + " AS posted_on, method, file_name FROM payment"
                        + " WHERE account_id = ? ORDER BY posted_at DESC LIMIT 1")
                .param(accountId)
                .query((rs, n) -> new LastPayment(Billing.money(rs.getBigDecimal("amount")),
                        rs.getObject("posted_on", LocalDate.class), rs.getString("method"), rs.getString("file_name")))
                .optional();
    }

    public List<Statement> statements(String accountId) {
        return db.sql("SELECT id, statement_month, period_start, period_end, amount, due_date FROM statement"
                        + " WHERE account_id = ? ORDER BY statement_month DESC")
                .param(accountId)
                .query((rs, n) -> new Statement(rs.getString("id"), rs.getString("statement_month"),
                        rs.getObject("period_start", LocalDate.class), rs.getObject("period_end", LocalDate.class),
                        Billing.money(rs.getBigDecimal("amount")), rs.getObject("due_date", LocalDate.class)))
                .list();
    }

    public List<Payment> payments(String accountId) {
        return db.sql("SELECT payment_id, " + POSTED_ON + " AS posted_on, amount, method, file_name FROM payment"
                        + " WHERE account_id = ? ORDER BY posted_at DESC")
                .param(accountId)
                .query((rs, n) -> new Payment(rs.getString("payment_id"), rs.getObject("posted_on", LocalDate.class),
                        Billing.money(rs.getBigDecimal("amount")), rs.getString("method"), rs.getString("file_name"),
                        "POSTED"))
                .list();
    }

    /** Active addresses first, then by id: the first one is the summary's service address. */
    public List<ServiceAddress> serviceAddresses(String accountId) {
        return db.sql("SELECT id, line1, line2, city, state, postal_code, service, active FROM service_address"
                        + " WHERE account_id = ? ORDER BY active DESC, id")
                .param(accountId)
                .query((rs, n) -> new ServiceAddress(rs.getString("id"), address(rs), rs.getString("service"),
                        rs.getBoolean("active") ? "ACTIVE" : "INACTIVE"))
                .list();
    }

    public Optional<Contact> contact(String accountId) {
        return db.sql("SELECT id, name, given_name, email FROM customer_account WHERE id = ?")
                .param(accountId)
                .query((rs, n) -> new Contact(rs.getString("id"), rs.getString("name"), rs.getString("given_name"),
                        rs.getString("email")))
                .optional();
    }

    /** The services offered in a 5-digit postal code; empty when none. */
    public List<String> servicesIn(String postalCode5) {
        return db.sql("SELECT services FROM serviceable_area WHERE postal_code = ?")
                .param(postalCode5)
                .query((rs, n) -> strings(rs.getArray("services")))
                .optional().orElse(List.of());
    }

    private static Address address(ResultSet rs) throws SQLException {
        return new Address(rs.getString("line1"), rs.getString("line2"), rs.getString("city"),
                rs.getString("state").trim(), rs.getString("postal_code"));
    }

    private static List<String> strings(Array array) throws SQLException {
        return Arrays.asList((String[]) array.getArray());
    }
}
