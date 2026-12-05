package com.demoutility.account.web;

import com.demoutility.account.cis.AccountUnknown;
import com.demoutility.account.cis.CisUnavailable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * RFC 9457 problems with fixed text (account-api.md "Errors"). Class 4: no detail or log line is built
 * from an exception message, because HTTP client and parser messages can carry a response body. Logs
 * carry a status number, a fixed reason or an exception class.
 */
@RestControllerAdvice
public class ProblemAdvice extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemAdvice.class);

    /**
     * The CIS is down, slow, broken, or refused our service token (AC #2). 503 is outside the listed
     * responses of these operations (noted for NIS-41); the portal shows any problem with Try again.
     */
    @ExceptionHandler({CisUnavailable.class, RestClientException.class, OAuth2AuthorizationException.class})
    ResponseEntity<Object> unavailable(Exception e) {
        LOG.warn("CIS unavailable: {}", reason(e));
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Account information is unavailable right now. Try again shortly.");
    }

    /**
     * A status number, a fixed reason or a class name, never a message. A failed token request names the
     * token endpoint's status: a 401 there is a wrong client id or secret, which an operator must be able
     * to tell from a CIS outage (found driving NIS-15).
     */
    static String reason(Exception e) {
        if (e instanceof CisUnavailable c) {
            return c.getMessage();
        }
        if (e instanceof OAuth2AuthorizationException o) {
            for (Throwable t = o.getCause(); t != null; t = t.getCause()) {
                if (t instanceof HttpStatusCodeException h) {
                    return "token endpoint status " + h.getStatusCode().value();
                }
            }
            return "token " + o.getError().getErrorCode();
        }
        return e.getClass().getName();
    }

    /** The token names an account the CIS does not hold: the contract's 403 for a missing account. */
    @ExceptionHandler({AccountUnknown.class, AccessDeniedException.class})
    ResponseEntity<Object> forbidden(RuntimeException e) {
        LOG.warn("Refused: {}", e.getClass().getSimpleName());
        return problem(HttpStatus.FORBIDDEN, "You don't have access to this.");
    }

    /** Anything unexpected: a fixed 500 (the class and first frame only, as mock-cis does). */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) {
        StackTraceElement at = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
        LOG.error("Unhandled {} at {}", e.getClass().getName(), at);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error.");
    }

    private static ResponseEntity<Object> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
