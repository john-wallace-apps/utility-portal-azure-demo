// resources.bicep (NIS-25): everything in the resource group. Called by main.bicep; see ADR-009 for how
// each workload signs in to each resource, and architecture.md §4 for the Azure column.
import { roleIds, workloads } from 'modules/roles.bicep'

param environmentName string
param location string
param tags object
param principalId string
param principalType string
param budgetEmail string
param budgetAmount int
param budgetStartDate string

@secure()
param postgresAdminPassword string
@secure()
param accountDbPassword string
@secure()
param cisDbPassword string
@secure()
param paymentDbPassword string

param jwtIssuerUri string
param jwtJwkSetUri string
param cisTokenUri string
param cisTokenScope string
param accountServiceExists bool
param mockCisExists bool
param notificationWorkerExists bool
param paymentProcessorExists bool
param appMinReplicas int

var token = uniqueString(subscription().id, environmentName, location)

// Postgres alone runs in centralus: on 2026-12-06 this subscription was refused B1ms in eastus2 (SkuNotAvailable,
// unpinned and zone 1) though the SKU list offers it; centralus took it. Cost is the same; queries cross
// regions (about 20-30 ms). The name carries the region; the earlier psql-upd-/pg-upd-<token> names are held
// by the failed creates.
var postgresLocation = 'centralus'

// --- monitoring: Log Analytics (1 GB/day cap: the services crash-loop on purpose until NIS-26 and NIS-34)
resource logs 'Microsoft.OperationalInsights/workspaces@2023-09-01' = {
  name: 'log-upd-${token}'
  location: location
  tags: tags
  properties: {
    sku: {
      name: 'PerGB2018'
    }
    retentionInDays: 30
    workspaceCapping: {
      dailyQuotaGb: 1
    }
  }
}

resource appInsights 'Microsoft.Insights/components@2020-02-02' = {
  name: 'appi-upd-${token}'
  location: location
  tags: tags
  kind: 'web'
  properties: {
    Application_Type: 'web'
    WorkspaceResourceId: logs.id
  }
}

// --- identities: one per workload, named as topics.json names them
module identities 'modules/identities.bicep' = {
  name: 'identities'
  params: {
    location: location
    tags: tags
  }
}

var principals = toObject(identities.outputs.list, e => e.name, e => e.principalId)
var identityRefs = toObject(identities.outputs.list, e => e.name, e => { resourceId: e.resourceId, clientId: e.clientId })

// --- registry: admin user off; each workload pulls with its own identity
resource registry 'Microsoft.ContainerRegistry/registries@2023-07-01' = {
  name: 'crupd${token}'
  location: location
  tags: tags
  sku: {
    name: 'Basic'
  }
  properties: {
    adminUserEnabled: false
  }
}

resource acrPull 'Microsoft.Authorization/roleAssignments@2022-04-01' = [for w in workloads: {
  name: guid(registry.id, w, roleIds.acrPull)
  scope: registry
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds.acrPull)
    principalId: principals[w]
    principalType: 'ServicePrincipal'
  }
}]

// --- Key Vault: RBAC; each workload reads only its own secret. Soft delete 7 days, purge protection off,
// so `azd down --purge` frees the name.
resource vault 'Microsoft.KeyVault/vaults@2023-07-01' = {
  name: 'kv-upd-${token}'
  location: location
  tags: tags
  properties: {
    tenantId: tenant().tenantId
    sku: {
      family: 'A'
      name: 'standard'
    }
    enableRbacAuthorization: true
    softDeleteRetentionInDays: 7
    publicNetworkAccess: 'Enabled'
  }
}

// Secret name -> the workload that reads it ('' = none: the admin password is NIS-34's runner only).
var dbSecrets = [
  { name: 'postgres-admin-password', reader: '', value: postgresAdminPassword }
  { name: 'account-db-password', reader: 'account-service', value: accountDbPassword }
  { name: 'cis-db-password', reader: 'mock-cis', value: cisDbPassword }
  { name: 'payment-db-password', reader: 'payment-processor', value: paymentDbPassword }
]

resource secret 'Microsoft.KeyVault/vaults/secrets@2023-07-01' = [for s in dbSecrets: {
  parent: vault
  name: s.name
  properties: {
    value: s.value
    contentType: 'password'
  }
}]

resource secretReader 'Microsoft.Authorization/roleAssignments@2022-04-01' = [for (s, i) in dbSecrets: if (!empty(s.reader)) {
  name: guid(vault.id, s.name, s.reader, roleIds.keyVaultSecretsUser)
  scope: secret[i]
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds.keyVaultSecretsUser)
    principalId: empty(s.reader) ? '' : principals[s.reader]
    principalType: 'ServicePrincipal'
  }
}]

resource deployerSecrets 'Microsoft.Authorization/roleAssignments@2022-04-01' = if (!empty(principalId)) {
  name: guid(vault.id, principalId, roleIds.keyVaultSecretsOfficer)
  scope: vault
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds.keyVaultSecretsOfficer)
    principalId: principalId
    principalType: principalType
  }
}

// --- event stream, queue, files, database
module eventHubs 'modules/eventhubs.bicep' = {
  name: 'eventhubs'
  params: {
    namespaceName: 'evh-upd-${token}'
    location: location
    tags: tags
    principals: principals
  }
}

module serviceBus 'modules/servicebus.bicep' = {
  name: 'servicebus'
  params: {
    namespaceName: 'sb-upd-${token}'
    location: location
    sku: 'Standard'
    disableLocalAuth: true
    tags: tags
  }
}

resource sbNamespace 'Microsoft.ServiceBus/namespaces@2024-01-01' existing = {
  name: 'sb-upd-${token}'
}

resource sbQueue 'Microsoft.ServiceBus/namespaces/queues@2024-01-01' existing = {
  parent: sbNamespace
  name: 'email-outbound'
}

// The Notification Worker sends and receives email commands on the queue, and nothing else. (A Mock CIS
// dead-letter reader, if NIS-17 needs one, is one more entry.)
var sbGrants = [
  { workload: 'notification-worker', role: 'serviceBusDataSender' }
  { workload: 'notification-worker', role: 'serviceBusDataReceiver' }
]

resource sbGrant 'Microsoft.Authorization/roleAssignments@2022-04-01' = [for g in sbGrants: {
  name: guid(sbNamespace.id, 'email-outbound', g.workload, g.role)
  scope: sbQueue
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds[g.role])
    principalId: principals[g.workload]
    principalType: 'ServicePrincipal'
  }
  dependsOn: [serviceBus]
}]

module storage 'modules/storage.bicep' = {
  name: 'storage'
  params: {
    accountName: 'stupd${token}'
    location: location
    tags: tags
    processorPrincipalId: principals['payment-processor']
    deployerPrincipalId: principalId
    deployerPrincipalType: principalType
  }
}

module postgres 'modules/postgres.bicep' = {
  name: 'postgres'
  params: {
    serverName: 'pg-upd-${token}-cus'
    location: postgresLocation
    tags: tags
    adminPassword: postgresAdminPassword
  }
}

// --- the services
module apps 'modules/apps.bicep' = {
  name: 'apps'
  params: {
    environmentName: environmentName
    location: location
    tags: tags
    logAnalyticsWorkspaceId: logs.id
    appInsightsConnectionString: appInsights.properties.ConnectionString
    registryServer: registry.properties.loginServer
    identities: identityRefs
    dbPasswordSecretUris: {
      'account-service': secret[1].properties.secretUri
      'mock-cis': secret[2].properties.secretUri
      'payment-processor': secret[3].properties.secretUri
    }
    jdbcBase: 'jdbc:postgresql://${postgres.outputs.host}:5432/${postgres.outputs.databaseName}?sslmode=require'
    kafkaBootstrap: eventHubs.outputs.kafkaBootstrap
    blobEndpoint: storage.outputs.blobEndpoint
    inboxContainer: storage.outputs.inboxContainer
    archiveContainer: storage.outputs.archiveContainer
    jwtIssuerUri: jwtIssuerUri
    jwtJwkSetUri: jwtJwkSetUri
    cisTokenUri: cisTokenUri
    cisTokenScope: cisTokenScope
    accountServiceExists: accountServiceExists
    mockCisExists: mockCisExists
    notificationWorkerExists: notificationWorkerExists
    paymentProcessorExists: paymentProcessorExists
    minReplicas: appMinReplicas
  }
  // An app's first revision reads its secret and pulls its image with its identity: the grants come first.
  dependsOn: [acrPull, secretReader]
}

// --- the portal (Free tier). azd deploys the build with the site's deployment token at deploy time.
resource portal 'Microsoft.Web/staticSites@2023-12-01' = {
  name: 'swa-upd-${token}'
  location: location
  tags: union(tags, { 'azd-service-name': 'portal' })
  sku: {
    name: 'Free'
    tier: 'Free'
  }
  properties: {}
}

// --- the resource-group budget: goes with azd down (the subscription one in main.bicep stays)
resource budget 'Microsoft.Consumption/budgets@2023-11-01' = {
  name: 'upd-demo-budget-rg-${environmentName}' // in the alert email: John filters on 'upd-demo-budget'
  properties: {
    category: 'Cost'
    amount: budgetAmount
    timeGrain: 'Monthly'
    timePeriod: {
      startDate: budgetStartDate
    }
    notifications: {
      actual80: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 80
        thresholdType: 'Actual'
        contactEmails: [budgetEmail]
      }
    }
  }
}

output registryLoginServer string = registry.properties.loginServer
output registryName string = registry.name
output containerAppsEnvironmentName string = apps.outputs.environmentName
output keyVaultName string = vault.name
output keyVaultUri string = vault.properties.vaultUri
output kafkaBootstrap string = eventHubs.outputs.kafkaBootstrap
output serviceBusHost string = serviceBus.outputs.namespaceHost
output postgresHost string = postgres.outputs.host
output blobEndpoint string = storage.outputs.blobEndpoint
output accountServiceFqdn string = apps.outputs.accountServiceFqdn
output mockCisFqdn string = apps.outputs.mockCisFqdn
output paymentJobName string = apps.outputs.paymentJobName
output portalHostname string = portal.properties.defaultHostname
