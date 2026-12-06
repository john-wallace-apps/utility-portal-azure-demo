package com.demoutility.cis.workqueue;

import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * cis.ops_setting: auto_confirm and auto_confirm_delay_seconds (seeded false and ADR-007's 10 s). A missing
 * or unreadable switch reads as OFF, so auto-confirm never acts on a setting nobody made.
 */
@Component
public class OpsSettings {

    static final String AUTO_CONFIRM = "auto_confirm";
    static final String DELAY = "auto_confirm_delay_seconds";
    static final int DEFAULT_DELAY = 10;

    public record Values(boolean autoConfirm, int autoConfirmDelaySeconds) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public OpsSettings(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    public Values get() {
        Map<String, String> v = new HashMap<>();
        jdbc.query("SELECT key, value FROM ops_setting WHERE key IN (?, ?)",
                rs -> { v.put(rs.getString(1), rs.getString(2)); }, AUTO_CONFIRM, DELAY);
        int delay;
        try {
            delay = Integer.parseInt(v.getOrDefault(DELAY, String.valueOf(DEFAULT_DELAY)));
        } catch (NumberFormatException e) {
            delay = DEFAULT_DELAY;
        }
        return new Values("true".equals(v.get(AUTO_CONFIRM)), delay);
    }

    /** Both keys in one transaction (the PUT replaces the settings whole). */
    public Values put(Values values) {
        tx.executeWithoutResult(s -> {
            upsert(AUTO_CONFIRM, String.valueOf(values.autoConfirm()));
            upsert(DELAY, String.valueOf(values.autoConfirmDelaySeconds()));
        });
        return get();
    }

    private void upsert(String key, String value) {
        jdbc.update("INSERT INTO ops_setting (key, value) VALUES (?, ?) ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value",
                key, value);
    }
}
