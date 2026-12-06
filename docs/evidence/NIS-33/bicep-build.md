# NIS-33 local Bicep build (2026-12-05)

`az bicep build --file infra/dev-servicebus.bicep --stdout` (azure-cli 2.94.0, Bicep 0.49.2).
- First build, API 2021-11-01: warning BCP037, `minimumTlsVersion` not allowed on that API version
  (it would have been dropped silently). Moved to `@2024-01-01`.
- Second build: no Bicep warnings (only az's own Python SyntaxWarning, unrelated).
- Compiled template: `dev-servicebus.compiled.json`. Resources: namespace (Basic, minimumTlsVersion
  1.2, disableLocalAuth `empty(queueRules)`, false for dev), queue (max delivery 5, dead-lettering on
  expiry, lock PT1M, TTL PT1H), queue-scoped rules `send` [Send] and `listen` [Listen]. Outputs: names
  and host only, no key, no listKeys.
