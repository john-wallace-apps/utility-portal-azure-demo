// servicebus.bicep (NIS-33): one Service Bus namespace with one queue. The dev namespace uses it
// (infra/dev-servicebus.bicep); NIS-25 reuses it for the Azure environment (infra/resources.bicep) with sku 'Standard'.
// The one home of the email-outbound queue's settings. local/servicebus-emulator/config.json copies them
// for the optional emulator profile: change both.
//
// Keys never leave Azure through this module: no output holds a key or calls the list-keys function, because
// deployment history keeps outputs. tools/dev/servicebus-dev.sh fetches the queue rules' connection
// strings straight into a gitignored .env.

@description('Namespace name, globally unique.')
param namespaceName string

param location string = resourceGroup().location

@allowed(['Basic', 'Standard'])
param sku string = 'Basic'

param queueName string = 'email-outbound'

@description('Queue-scoped shared access rules, each {name, rights}; rights only Send or Listen. Rules need disableLocalAuth false.')
param queueRules array = []

@description('True (the default): the namespace takes Entra ID only (managed identity, NIS-25). The dev namespace passes false for its SAS rules. Its own parameter since NIS-25: before, one reader rule turned SAS on for the whole namespace (NIS-33 review F4).')
param disableLocalAuth bool = true

param tags object = {}

resource namespace 'Microsoft.ServiceBus/namespaces@2024-01-01' = {
  name: namespaceName
  location: location
  tags: tags
  sku: {
    name: sku
    tier: sku
  }
  properties: {
    minimumTlsVersion: '1.2'
    disableLocalAuth: disableLocalAuth
  }
}

resource queue 'Microsoft.ServiceBus/namespaces/queues@2024-01-01' = {
  parent: namespace
  name: queueName
  properties: {
    maxDeliveryCount: 5 // architecture.md §3.3: five tries, then the dead-letter queue
    deadLetteringOnMessageExpiration: true
    lockDuration: 'PT1M'
    defaultMessageTimeToLive: 'PT1H'
    requiresSession: false
  }
}

resource rules 'Microsoft.ServiceBus/namespaces/queues/authorizationRules@2024-01-01' = [for rule in queueRules: {
  parent: queue
  name: rule.name
  properties: {
    rights: rule.rights
  }
}]

output namespaceName string = namespace.name
output namespaceHost string = '${namespace.name}.servicebus.windows.net'
output queueName string = queue.name
output ruleNames array = [for (rule, i) in queueRules: rules[i].name]
