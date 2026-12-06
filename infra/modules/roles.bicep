// roles.bicep (NIS-25): the one home of the built-in role ids this environment assigns. Every assignment
// imports these; test-arm.sh fails on any role id not listed here (Owner, Contributor, User Access
// Administrator can never slip in).
@export()
var roleIds = {
  acrPull: '7f951dda-4ed3-4680-a7ca-43fe172d538d'
  keyVaultSecretsUser: '4633458b-17de-408a-b874-0445c86b69e6'
  keyVaultSecretsOfficer: 'b86a8fe4-44ce-4948-aee5-eccb2c155cd7'
  eventHubsDataSender: '2b629674-e913-4c01-ae53-ef4638d8f975'
  eventHubsDataReceiver: 'a638d3c7-ab3a-418d-83e6-5f17a39d4fde'
  serviceBusDataSender: '69a216fc-b8fb-44d8-bc22-1f3c2cd27a39'
  serviceBusDataReceiver: '4f6d3b9b-027b-4f4c-9142-0e5a2a2247e0'
  storageBlobDataContributor: 'ba92f5b4-2d11-453d-a403-e96b0029c9fe'
}

@export()
@description('The four workloads, named as contracts/events/topics.json names producers and consumers. One user-assigned identity each.')
var workloads = ['account-service', 'mock-cis', 'notification-worker', 'payment-processor']
