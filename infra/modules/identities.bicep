// identities.bicep (NIS-25): one user-assigned identity per workload, named as contracts/events/topics.json
// names the producers and consumers (roles.bicep `workloads`). Its own module so the principal ids reach the
// caller as plain objects keyed by workload name.
import { workloads } from 'roles.bicep'

param location string
param tags object

resource identity 'Microsoft.ManagedIdentity/userAssignedIdentities@2023-01-31' = [for w in workloads: {
  name: 'id-upd-${w}'
  location: location
  tags: tags
}]

output list array = [for (w, i) in workloads: {
  name: w
  principalId: identity[i].properties.principalId
  resourceId: identity[i].id
  clientId: identity[i].properties.clientId
}]
