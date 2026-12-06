# NIS-33 drive (2026-12-05, Platform, nisource-interview-6a)

John's word for the first create: "1. yes" (on the card). Subscription: Azure subscription 1.

## up
`tools/dev/servicebus-dev.sh up` -> resource group Succeeded; deployment outputs namespaceName
`sb-upd-dev-xouse22rctjw4`, namespaceHost `sb-upd-dev-xouse22rctjw4.servicebus.windows.net`, queueName
`email-outbound` (names only; no key in the outputs).

## show (what Azure built, read back)
```
servicebus-dev: subscription Azure subscription 1 (7ecc3e41-7174-41ba-aafa-91f1dcfd865e)
{
  "disableLocalAuth": false,
  "minimumTlsVersion": "1.2",
  "name": "sb-upd-dev-xouse22rctjw4",
  "sku": "Basic",
  "tags": {
    "purpose": "upd-dev-delete-after-2026-12-09"
  }
}
{
  "activeMessages": 0,
  "deadLetteringOnMessageExpiration": true,
  "deadLetters": 0,
  "defaultMessageTimeToLive": "PT1H",
  "lockDuration": "PT1M",
  "maxDeliveryCount": 5
}
[
  {
    "name": "send",
    "rights": [
      "Send"
    ]
  },
  {
    "name": "listen",
    "rights": [
      "Listen"
    ]
  }
]
```
Namespace-level rules: only Azure's own `RootManageSharedAccessKey` (always created); nothing in this
repo or in `.env` uses it.

## env
`tools/dev/servicebus-dev.sh env` -> "wrote SERVICEBUS_SEND_CONNECTION and SERVICEBUS_LISTEN_CONNECTION to
.../wt/NIS-33/.env (values not shown)". Checked by count only: `grep -c '^SERVICEBUS_SEND_CONNECTION=Endpoint' .env`
-> 1, same for LISTEN -> 1; `stat -f %Lp .env` -> 600; `git status` shows no .env.

## live send and receive (`sb_check.py`, azure-servicebus 7.15.0, scratch venv, reads .env, prints no key)
```
send with 'send': ok (message_id nis33-00d83d3c-a)
receive with 'send': denied (ServiceBusAuthorizationError)
send with 'listen': denied (ServiceBusAuthorizationError)
receive with 'listen': ['nis33-00d83d3c-a'], completed
dead-lettered with 'listen': nis33-00d83d3c-b
peek DLQ with 'listen': [('nis33-00d83d3c-b', 'nis-33-check')]
cleaned DLQ: nis33-00d83d3c-b
```
- Each rule does its one job: `send` cannot receive, `listen` cannot send.
- A dead-lettered message lands in the DLQ, and `listen` can PEEK it with its reason: the read NIS-17
  needs for the ops dead-letter count, without Manage (the counsel's open FACT, now checked).
- Clean-up: the DLQ message was completed; `show` afterwards: activeMessages 0, deadLetters 0.
- `grep -c SharedAccessKey` over both outputs: 0.
- Not driven here: the 5-deliveries-then-dead-letter path (NIS-18's integration test, per counsel);
  maxDeliveryCount 5 is read back above.
