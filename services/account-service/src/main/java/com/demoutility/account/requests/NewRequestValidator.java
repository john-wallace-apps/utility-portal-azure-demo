package com.demoutility.account.requests;

import com.demoutility.contracts.BusinessZone;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks a NewServiceRequest (account-api.openapi.yaml) and rebuilds it in CANONICAL form: only the
 * contract's fields, in a fixed order, defaults not applied. The canonical body is what is stored and
 * what an idempotent retry is compared with, so whitespace, key order or an unknown field never makes a
 * false 409, and any real change does (NIS-14 plan; told to UI).
 *
 * <p>Every message is fixed customer copy, shown word for word by the portal (NewRequestPage), and never
 * echoes a submitted value (account-api.md "Errors", class 4). Rules here duplicate the yaml's field
 * rules; ValidatorContractTest judges them against the yaml so the two cannot drift silently.
 */
public final class NewRequestValidator {

    /** One entry of a 422's errors[]: an RFC 6901 pointer into the body and a fixed message. */
    public record FieldError(String pointer, String message) {}

    /** The outcome: the canonical body, or the errors (never both). */
    public record Checked(ObjectNode body, List<FieldError> errors) {
        public boolean ok() {
            return errors.isEmpty();
        }
    }

    static final String REQUIRED = "This field is required.";
    static final String TYPE = "Choose start, stop or move service.";
    static final String LINE1 = "Enter the street address (up to 100 characters).";
    static final String LINE2 = "Use up to 100 characters for the second address line.";
    static final String CITY = "Enter the city (up to 60 characters).";
    static final String STATE = "Enter the two-letter state code.";
    static final String ZIP = "Enter a 5-digit ZIP code.";
    static final String DATE = "Enter a valid date.";
    static final String FUTURE = "Choose a date after today.";
    static final String SERVICE_ADDRESS = "Choose one of your service addresses.";
    static final String DELIVERY = "Choose mail or email for the final bill.";
    static final String MAIL_ADDRESS = "Enter the address to mail the final bill to.";
    static final String READING = "Choose how the final meter reading is taken.";
    static final String PHONE = "Enter a phone number (up to 30 characters).";
    static final String NOTES = "Use up to 300 characters for access notes.";
    static final String FLAG = "Choose yes or no.";

    private static final Pattern STATE_CODE = Pattern.compile("^[A-Z]{2}$");
    private static final Pattern POSTAL = Pattern.compile("^\\d{5}(-\\d{4})?$");
    private static final Pattern ISO_DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Set<String> TYPES = Set.of("START", "STOP", "MOVE");

    private final Clock clock;

    public NewRequestValidator(Clock clock) {
        this.clock = clock;
    }

    public Checked check(JsonNode in) {
        List<FieldError> errors = new ArrayList<>();
        ObjectNode out = JsonNodeFactory.instance.objectNode();
        if (in == null || !in.isObject()) {
            errors.add(new FieldError("", REQUIRED));
            return new Checked(null, errors);
        }
        String type = text(in, "type");
        if (type == null || !TYPES.contains(type)) {
            errors.add(new FieldError("/type", TYPE));
            return new Checked(null, errors);
        }
        out.put("type", type);
        LocalDate today = BusinessZone.today(clock);
        if (!type.equals("START")) {
            stop(in.get("stop"), out, errors, today);
        }
        if (!type.equals("STOP")) {
            start(in.get("start"), out, errors, today);
        }
        if (type.equals("STOP")) {
            finalBill(in.get("finalBill"), out, errors);
            String reading = text(in, "finalReading");
            if (!"REMOTE".equals(reading) && !"ON_SITE".equals(reading)) {
                errors.add(new FieldError("/finalReading", READING));
            } else {
                out.put("finalReading", reading);
            }
        } else {
            meterAccess(in.get("meterAccess"), type.equals("START"), out, errors);
        }
        JsonNode notify = in.get("notifyEmail");
        if (notify != null && !notify.isNull()) {
            if (notify.isBoolean()) {
                out.put("notifyEmail", notify.booleanValue());
            } else {
                errors.add(new FieldError("/notifyEmail", FLAG));
            }
        }
        return errors.isEmpty() ? new Checked(out, List.of()) : new Checked(null, List.copyOf(errors));
    }

    private void stop(JsonNode stop, ObjectNode out, List<FieldError> errors, LocalDate today) {
        if (stop == null || !stop.isObject()) {
            errors.add(new FieldError("/stop", REQUIRED));
            return;
        }
        ObjectNode o = out.putObject("stop");
        String id = text(stop, "serviceAddressId");
        if (id == null || id.isBlank()) {
            errors.add(new FieldError("/stop/serviceAddressId", SERVICE_ADDRESS));
        } else {
            o.put("serviceAddressId", id);
        }
        date(stop, "/stop/date", o, errors, today);
    }

    private void start(JsonNode start, ObjectNode out, List<FieldError> errors, LocalDate today) {
        if (start == null || !start.isObject()) {
            errors.add(new FieldError("/start", REQUIRED));
            return;
        }
        ObjectNode o = out.putObject("start");
        address(start.get("address"), "/start/address", o, errors);
        date(start, "/start/date", o, errors, today);
    }

    private void finalBill(JsonNode bill, ObjectNode out, List<FieldError> errors) {
        if (bill == null || !bill.isObject()) {
            errors.add(new FieldError("/finalBill", REQUIRED));
            return;
        }
        ObjectNode o = out.putObject("finalBill");
        String delivery = text(bill, "delivery");
        if (!"MAIL".equals(delivery) && !"EMAIL".equals(delivery)) {
            errors.add(new FieldError("/finalBill/delivery", DELIVERY));
            return;
        }
        o.put("delivery", delivery);
        JsonNode address = bill.get("address");
        if (delivery.equals("MAIL") && (address == null || address.isNull())) {
            errors.add(new FieldError("/finalBill/address", MAIL_ADDRESS));
        } else if (address != null && !address.isNull()) {
            address(address, "/finalBill/address", o, errors);
        }
    }

    private void meterAccess(JsonNode access, boolean required, ObjectNode out, List<FieldError> errors) {
        if (access == null || access.isNull()) {
            if (required) {
                errors.add(new FieldError("/meterAccess", REQUIRED));
            }
            return;
        }
        if (!access.isObject()) {
            errors.add(new FieldError("/meterAccess", REQUIRED));
            return;
        }
        ObjectNode o = out.putObject("meterAccess");
        String phone = text(access, "phone");
        if (phone == null || phone.isBlank() || phone.length() > 30) {
            errors.add(new FieldError("/meterAccess/phone", PHONE));
        } else {
            o.put("phone", phone);
        }
        JsonNode notes = access.get("notes");
        if (notes != null && !notes.isNull()) {
            if (!notes.isTextual() || notes.textValue().length() > 300) {
                errors.add(new FieldError("/meterAccess/notes", NOTES));
            } else {
                o.put("notes", notes.textValue());
            }
        }
    }

    private void address(JsonNode a, String at, ObjectNode parent, List<FieldError> errors) {
        if (a == null || !a.isObject()) {
            errors.add(new FieldError(at, REQUIRED));
            return;
        }
        ObjectNode o = parent.putObject("address");
        string(a, "line1", at, 1, 100, LINE1, o, errors);
        JsonNode line2 = a.get("line2");
        if (line2 != null && !line2.isNull()) {
            string(a, "line2", at, 0, 100, LINE2, o, errors);
        }
        string(a, "city", at, 1, 60, CITY, o, errors);
        matching(a, "state", at, STATE_CODE, STATE, o, errors);
        matching(a, "postalCode", at, POSTAL, ZIP, o, errors);
    }

    private void date(JsonNode parent, String at, ObjectNode out, List<FieldError> errors, LocalDate today) {
        String value = text(parent, "date");
        LocalDate date;
        try {
            date = value != null && ISO_DATE.matcher(value).matches() ? LocalDate.parse(value) : null;
        } catch (DateTimeParseException e) {
            date = null;
        }
        if (date == null) {
            errors.add(new FieldError(at, DATE));
        } else if (!date.isAfter(today)) {
            errors.add(new FieldError(at, FUTURE));
        } else {
            out.put("date", value);
        }
    }

    private static void string(JsonNode a, String field, String at, int min, int max, String message, ObjectNode o,
            List<FieldError> errors) {
        String v = text(a, field);
        if (v == null || v.length() < min || v.length() > max || (min > 0 && v.isBlank())) {
            errors.add(new FieldError(at + "/" + field, message));
        } else {
            o.put(field, v);
        }
    }

    private static void matching(JsonNode a, String field, String at, Pattern p, String message, ObjectNode o,
            List<FieldError> errors) {
        String v = text(a, field);
        if (v == null || !p.matcher(v).matches()) {
            errors.add(new FieldError(at + "/" + field, message));
        } else {
            o.put(field, v);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isTextual() ? v.textValue() : null;
    }
}
