// eventhubs.bicep (NIS-25): the Event Hubs namespace (Kafka endpoint) and its six hubs, all from
// contracts/events/topics.json, the one home of the topics (NIS-5). The rights are derived from the same
// file's producer and consumers, never typed here:
//   - the producer: Data Sender on its hub (only payment-processor sends on payments: NIS-14 counsel);
//   - each consumer: Data Receiver on the hub, and Data Sender on <hub>.dlt (consumers write the DLT,
//     events.md "Poison messages").
// No role at namespace scope, and no shared access key: local auth is off, Entra only (ADR-009).
import { roleIds } from 'roles.bicep'

param namespaceName string
param location string
param tags object

@description('Principal id per workload name, e.g. {"account-service": "<guid>"}.')
param principals object

@description('Source hubs keep 7 days (the Standard maximum, no extra cost), so a consumer scaled to zero before NIS-30 loses nothing (review F6). DLTs keep the contract\'s days.')
param sourceRetentionDays int = 7

var topicsDoc = loadJsonContent('../../contracts/events/topics.json')
var dlt = topicsDoc.deadLetterSuffix

var hubs = flatten(map(topicsDoc.topics, t => [
  { name: t.name, retention: sourceRetentionDays }
  { name: '${t.name}${dlt}', retention: topicsDoc.deadLetterRetentionDays }
]))

var hubNames = map(hubs, h => h.name)

var grants = concat(
  map(topicsDoc.topics, t => { hub: t.name, workload: t.producer, role: 'eventHubsDataSender' }),
  flatten(map(topicsDoc.topics, t => map(t.consumers, c => { hub: t.name, workload: c, role: 'eventHubsDataReceiver' }))),
  flatten(map(topicsDoc.topics, t => map(t.consumers, c => { hub: '${t.name}${dlt}', workload: c, role: 'eventHubsDataSender' })))
)

resource namespace 'Microsoft.EventHub/namespaces@2024-01-01' = {
  name: namespaceName
  location: location
  tags: tags
  sku: {
    name: 'Standard' // Kafka needs Standard
    tier: 'Standard'
    capacity: 1
  }
  properties: {
    disableLocalAuth: true
    isAutoInflateEnabled: false // cost cap: one throughput unit (Operator seat)
    minimumTlsVersion: '1.2'
  }
}

resource hub 'Microsoft.EventHub/namespaces/eventhubs@2024-01-01' = [for h in hubs: {
  parent: namespace
  name: h.name
  properties: {
    partitionCount: topicsDoc.partitions
    messageRetentionInDays: h.retention
  }
}]

resource grant 'Microsoft.Authorization/roleAssignments@2022-04-01' = [for g in grants: {
  name: guid(namespace.id, g.hub, g.workload, g.role)
  scope: hub[indexOf(hubNames, g.hub)] // the one hub; ARM rejects an `existing` copy of a hub this template also creates
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds[g.role])
    principalId: principals[g.workload]
    principalType: 'ServicePrincipal'
  }
}]

output namespaceName string = namespace.name
output kafkaBootstrap string = '${namespace.name}.servicebus.windows.net:9093'
output hubNames array = [for h in hubs: h.name]
