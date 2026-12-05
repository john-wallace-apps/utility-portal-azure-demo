package com.demoutility.cis.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * RFC 9457 problems for every error (account-api.md, "Errors"). Class 4: no `detail`, message or log
 * line is ever built from an exception message or from request content, because Jackson's and
 * Postgres's messages quote the input (customer addresses on /addresses/check). Logs carry the
 * exception class only.
 */
@RestControllerAdvice
public class ProblemAdvice extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemAdvice.class);
    private static final String INVALID = "The request is not valid.";

    @ExceptionHandler(Rejected.class)
    ResponseEntity<Object> rejected(Rejected e) {
        return unprocessable(e.errors());
    }

    @ExceptionHandler(NotFound.class)
    ResponseEntity<Object> notFound(NotFound e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No such resource."));
    }

    /** Anything unexpected: a fixed 500, safe to resend (each batch row commits on its own). */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) {
        StackTraceElement at = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
        LOG.error("Unhandled {} at {}", e.getClass().getName(), at);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error; safe to retry."));
    }

    /** Bean Validation: field paths like payments[3].amount become /payments/3/amount. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return unprocessable(e.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldError(pointer(f.getField()), f.getDefaultMessage()))
                .toList());
    }

    /** Malformed JSON or a wrong type: 422 at the field's pointer, never the parser's message. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        LOG.info("Unreadable request body ({})", e.getCause() == null ? "none" : e.getCause().getClass().getSimpleName());
        if (e.getCause() instanceof JsonMappingException m && !m.getPath().isEmpty()) {
            StringBuilder p = new StringBuilder();
            for (JsonMappingException.Reference r : m.getPath()) {
                p.append('/').append(r.getFieldName() != null ? escape(r.getFieldName()) : String.valueOf(r.getIndex()));
            }
            return unprocessable(List.of(new FieldError(p.toString(), "has the wrong type or format")));
        }
        String what = e.getCause() instanceof JsonProcessingException ? "is not valid JSON" : "is missing or unreadable";
        return unprocessable(List.of(new FieldError("", "the body " + what)));
    }

    private static ResponseEntity<Object> unprocessable(List<FieldError> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, INVALID);
        problem.setProperty("errors", errors);
        return ResponseEntity.unprocessableEntity().body(problem);
    }

    static String pointer(String field) {
        StringBuilder p = new StringBuilder();
        for (String part : field.split("\\.")) {
            int bracket = part.indexOf('[');
            if (bracket < 0) {
                p.append('/').append(escape(part));
            } else {
                p.append('/').append(escape(part.substring(0, bracket)))
                        .append('/').append(part, bracket + 1, part.length() - 1);
            }
        }
        return p.toString();
    }

    private static String escape(String token) {
        return token.replace("~", "~0").replace("/", "~1");
    }
}
