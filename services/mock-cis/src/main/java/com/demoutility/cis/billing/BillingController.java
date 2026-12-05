package com.demoutility.cis.billing;

import com.demoutility.cis.billing.Billing.AddressCheckRequest;
import com.demoutility.cis.billing.Billing.AddressCheckResult;
import com.demoutility.cis.billing.Billing.Contact;
import com.demoutility.cis.billing.Billing.Payment;
import com.demoutility.cis.billing.Billing.Service;
import com.demoutility.cis.billing.Billing.ServiceAddress;
import com.demoutility.cis.billing.Billing.Statement;
import com.demoutility.cis.billing.Billing.Summary;
import com.demoutility.cis.web.NotFound;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * cis-internal.openapi.yaml's reads and the address check. The account id is trusted only because the
 * caller holds cis.internal (SecurityConfig); a malformed or unknown id is 404. Nothing here logs a
 * request or a response (class 4).
 */
@RestController
@RequestMapping("/internal")
public class BillingController {

    private static final Pattern ACCOUNT_ID = Pattern.compile("^\\d{4}-\\d{4}-\\d{2}$");

    private final BillingRepository repo;

    public BillingController(BillingRepository repo) {
        this.repo = repo;
    }

    /**
     * The summary's rules where the contract is silent (CIS behaviour, also in the README):
     * serviceAddress is the lowest-id active address, else the lowest-id address; service is ACTIVE when
     * the account is ACTIVE and that address is active; dueDate is the newest statement's due date while
     * something is owed, else null; lastPayment is the newest posting, else null.
     */
    @GetMapping("/accounts/{accountId}/summary")
    public Summary summary(@PathVariable String accountId) {
        String status = existing(accountId);
        ServiceAddress address = repo.serviceAddresses(accountId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Account has no service address"));
        boolean active = "ACTIVE".equals(status) && "ACTIVE".equals(address.status());
        BigDecimal due = repo.balance(accountId);
        return new Summary(accountId, address.address(), new Service(active ? "ACTIVE" : "INACTIVE", address.commodity()),
                Billing.money(due), due.signum() > 0 ? repo.newestDueDate(accountId).orElse(null) : null,
                repo.lastPayment(accountId).orElse(null));
    }

    @GetMapping("/accounts/{accountId}/statements")
    public List<Statement> statements(@PathVariable String accountId) {
        existing(accountId);
        return repo.statements(accountId);
    }

    @GetMapping("/accounts/{accountId}/payments")
    public List<Payment> payments(@PathVariable String accountId) {
        existing(accountId);
        return repo.payments(accountId);
    }

    @GetMapping("/accounts/{accountId}/service-addresses")
    public List<ServiceAddress> serviceAddresses(@PathVariable String accountId) {
        existing(accountId);
        return repo.serviceAddresses(accountId);
    }

    @GetMapping("/accounts/{accountId}/contact")
    public Contact contact(@PathVariable String accountId) {
        return valid(accountId) ? repo.contact(accountId).orElseThrow(NotFound::new) : notFound();
    }

    /** Serviceable when the 5-digit postal code is in serviceable_area; not serviceable is a 200. */
    @PostMapping("/addresses/check")
    public AddressCheckResult check(@Valid @RequestBody AddressCheckRequest request) {
        List<String> services = repo.servicesIn(request.address().postalCode().substring(0, 5));
        return new AddressCheckResult(!services.isEmpty(), services);
    }

    private String existing(String accountId) {
        return valid(accountId) ? repo.accountStatus(accountId).orElseThrow(NotFound::new) : notFound();
    }

    private static boolean valid(String accountId) {
        return ACCOUNT_ID.matcher(accountId).matches();
    }

    private static <T> T notFound() {
        throw new NotFound();
    }
}
