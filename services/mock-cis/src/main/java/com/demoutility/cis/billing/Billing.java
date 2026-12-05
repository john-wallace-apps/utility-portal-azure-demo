package com.demoutility.cis.billing;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** The response and request shapes of cis-internal.openapi.yaml (shared shapes from account-api). */
public final class Billing {

    private Billing() {}

    /** Money is a decimal string with two places, never a float (account-api Money). */
    public static String money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }

    /** account-api Address; line2 is omitted when absent (it is not nullable in the contract). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Address(
            @NotNull @Size(min = 1, max = 100) String line1,
            @Size(max = 100) String line2,
            @NotNull @Size(min = 1, max = 60) String city,
            @NotNull @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter state code") String state,
            @NotNull @Pattern(regexp = "^\\d{5}(-\\d{4})?$", message = "must be a ZIP or ZIP+4") String postalCode) {}

    public record Service(String status, String commodity) {}

    public record LastPayment(String amount, LocalDate postedOn, String method, String fileName) {}

    public record Summary(String accountId, Address serviceAddress, Service service, String amountDue,
            LocalDate dueDate, LastPayment lastPayment) {}

    public record Statement(String id, String statementMonth, LocalDate periodStart, LocalDate periodEnd,
            String amount, LocalDate dueDate) {}

    public record Payment(String id, LocalDate postedOn, String amount, String method, String fileName, String status) {}

    public record ServiceAddress(String id, Address address, String commodity, String status) {}

    /** Customer data (class 4): returned to the caller, never logged. */
    public record Contact(String accountId, String name, String givenName, String email) {}

    public record AddressCheckRequest(@NotNull @Valid Address address) {}

    public record AddressCheckResult(boolean serviceable, List<String> services) {}
}
