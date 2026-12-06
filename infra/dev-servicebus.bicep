// dev-servicebus.bicep (NIS-33): the DEV namespace for local runs, deployed into rg-upd-dev by
// tools/dev/servicebus-dev.sh up. Delete it after 2026-12-09 (the tunnel fallback, ADR-006, uses it
// until the demo is over): tools/dev/servicebus-dev.sh down.
// Region and names live here, never as module defaults.

param location string = 'eastus2'

module servicebus 'modules/servicebus.bicep' = {
  name: 'servicebus-dev'
  params: {
    namespaceName: 'sb-upd-dev-${uniqueString(resourceGroup().id)}'
    location: location
    sku: 'Basic'
    // SAS stays on here: the local stack and the tunnel fallback use the queue rules' connection strings.
    disableLocalAuth: false
    // The Notification Worker's two sides. The Mock CIS dead-letter reader (NIS-17), if it needs one,
    // is one more Listen entry here.
    queueRules: [
      { name: 'send', rights: ['Send'] }
      { name: 'listen', rights: ['Listen'] }
    ]
    tags: {
      purpose: 'upd-dev-delete-after-2026-12-09'
    }
  }
}

output namespaceName string = servicebus.outputs.namespaceName
output namespaceHost string = servicebus.outputs.namespaceHost
output queueName string = servicebus.outputs.queueName
