# NIS-33 live check. Reads the two connection strings from the given .env and NEVER prints them.
import sys, uuid
from azure.servicebus import ServiceBusClient, ServiceBusMessage, ServiceBusSubQueue
env = dict(l.split("=", 1) for l in open(sys.argv[1]).read().splitlines() if "=" in l and not l.startswith("#"))
SEND, LISTEN, Q = env["SERVICEBUS_SEND_CONNECTION"], env["SERVICEBUS_LISTEN_CONNECTION"], "email-outbound"
def expect_denied(label, fn):
    try:
        fn(); print(f"{label}: ALLOWED (unexpected)")
    except Exception as e:
        print(f"{label}: denied ({type(e).__name__})")
run = uuid.uuid4().hex[:8]
with ServiceBusClient.from_connection_string(SEND) as c, c.get_queue_sender(Q) as s:
    s.send_messages(ServiceBusMessage("nis-33 live check", message_id=f"nis33-{run}-a"))
    print(f"send with 'send': ok (message_id nis33-{run}-a)")
def recv_with_send():
    with ServiceBusClient.from_connection_string(SEND) as c, c.get_queue_receiver(Q, max_wait_time=5) as r:
        r.receive_messages(max_wait_time=5)
expect_denied("receive with 'send'", recv_with_send)
def send_with_listen():
    with ServiceBusClient.from_connection_string(LISTEN) as c, c.get_queue_sender(Q) as s:
        s.send_messages(ServiceBusMessage("x"))
expect_denied("send with 'listen'", send_with_listen)
with ServiceBusClient.from_connection_string(LISTEN) as c, c.get_queue_receiver(Q, max_wait_time=10) as r:
    got = r.receive_messages(max_message_count=10, max_wait_time=10)
    for m in got:
        r.complete_message(m)
    print(f"receive with 'listen': {[m.message_id for m in got]}, completed")
# dead-letter path, and NIS-17's read: peek the DLQ with 'listen'
with ServiceBusClient.from_connection_string(SEND) as c, c.get_queue_sender(Q) as s:
    s.send_messages(ServiceBusMessage("nis-33 dlq check", message_id=f"nis33-{run}-b"))
with ServiceBusClient.from_connection_string(LISTEN) as c:
    with c.get_queue_receiver(Q, max_wait_time=10) as r:
        for m in r.receive_messages(max_wait_time=10):
            r.dead_letter_message(m, reason="nis-33-check")
            print(f"dead-lettered with 'listen': {m.message_id}")
    with c.get_queue_receiver(Q, sub_queue=ServiceBusSubQueue.DEAD_LETTER, max_wait_time=10) as d:
        peeked = d.peek_messages(max_message_count=10)
        print(f"peek DLQ with 'listen': {[(m.message_id, m.dead_letter_reason) for m in peeked]}")
        for m in d.receive_messages(max_message_count=10, max_wait_time=10):
            d.complete_message(m)
            print(f"cleaned DLQ: {m.message_id}")
