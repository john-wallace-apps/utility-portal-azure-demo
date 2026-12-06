package com.demoutility.account.requests;

import static org.assertj.core.api.Assertions.assertThat;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** NIS-22: with the agent the correlation id is the server span's trace id; without it, today's rules. */
class TraceTest {

    private static final String HEX32 = "^[0-9a-f]{32}$";   // account.service_request.correlation_id (NIS-37)
    private static final String AGENT_TRACE = "4bf92f3577b34da6a3ce929d0e0e4736";
    private static final String AGENT_SPAN = "00f067aa0ba902b7";
    private static final String HEADER_TRACE = "0af7651916cd43dd8448eb211c80319c";
    private static final String HEADER = "00-" + HEADER_TRACE + "-b7ad6b7169203331-01";
    private static final UUID EVENT = UUID.fromString("12345678-9abc-def0-1234-56789abcdef0");

    private static Scope agentSpan() {
        return Span.wrap(SpanContext.create(AGENT_TRACE, AGENT_SPAN, TraceFlags.getSampled(), TraceState.getDefault()))
                .makeCurrent();
    }

    @Test
    void withTheAgentTheServerSpansTraceIsTheCorrelationIdAndTheEventsParent() {
        try (Scope ignored = agentSpan()) {
            assertThat(Trace.idFrom(null)).isEqualTo(AGENT_TRACE).matches(HEX32);
            assertThat(Trace.idFrom(HEADER)).as("the agent already continued any header").isEqualTo(AGENT_TRACE);
            assertThat(Trace.parent(AGENT_TRACE, EVENT)).isEqualTo("00-" + AGENT_TRACE + "-" + AGENT_SPAN + "-01");
            assertThat(Trace.parent(HEADER_TRACE, EVENT)).as("a span from another trace is not the parent")
                    .isEqualTo("00-" + HEADER_TRACE + "-123456789abcdef0-01");
        }
    }

    @Test
    void withoutTheAgentTodaysRulesHold() {
        assertThat(Span.current().getSpanContext().isValid()).isFalse();
        assertThat(Trace.idFrom(HEADER)).isEqualTo(HEADER_TRACE);
        assertThat(Trace.idFrom(null)).matches(HEX32).isNotEqualTo(Trace.idFrom(null));
        assertThat(Trace.idFrom("00-" + "0".repeat(32) + "-b7ad6b7169203331-01")).matches(HEX32).isNotEqualTo("0".repeat(32));
        assertThat(Trace.parent(HEADER_TRACE, EVENT)).isEqualTo("00-" + HEADER_TRACE + "-123456789abcdef0-01");
    }
}
