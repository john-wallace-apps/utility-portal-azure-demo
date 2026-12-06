// storage.bicep (NIS-25): the payment-file storage account (architecture §3.2), from NIS-20's counsel (a)-(f).
//   - Hierarchical namespace ON: Blob SFTP needs it (NIS-29's demo runbook). One-way: decided before the
//     first deploy.
//   - No shared key and no public blob access: the processor signs in with its managed identity.
//   - Blob soft delete 7 days, so the processor's inbox delete is undoable.
//   - The processor gets Blob Data Contributor on each of its two containers, never the account.
import { roleIds } from 'roles.bicep'

param accountName string
param location string
param tags object
param processorPrincipalId string

@description('Deployer (John) gets Blob Data Contributor on the inbox, to drop test files. Empty: none.')
param deployerPrincipalId string = ''
param deployerPrincipalType string = 'User'

param inboxContainer string = 'payments-inbox'
param archiveContainer string = 'payments-archive'

resource account 'Microsoft.Storage/storageAccounts@2023-05-01' = {
  name: accountName
  location: location
  tags: tags
  kind: 'StorageV2'
  sku: {
    name: 'Standard_LRS'
  }
  properties: {
    isHnsEnabled: true
    allowSharedKeyAccess: false
    allowBlobPublicAccess: false
    minimumTlsVersion: 'TLS1_2'
    supportsHttpsTrafficOnly: true
    defaultToOAuthAuthentication: true
    accessTier: 'Hot'
  }
}

resource blob 'Microsoft.Storage/storageAccounts/blobServices@2023-05-01' = {
  parent: account
  name: 'default'
  properties: {
    deleteRetentionPolicy: {
      enabled: true
      days: 7
    }
    containerDeleteRetentionPolicy: {
      enabled: true
      days: 7
    }
  }
}

resource containers 'Microsoft.Storage/storageAccounts/blobServices/containers@2023-05-01' = [for c in [inboxContainer, archiveContainer]: {
  parent: blob
  name: c
  properties: {
    publicAccess: 'None'
  }
}]

resource processorGrant 'Microsoft.Authorization/roleAssignments@2022-04-01' = [for (c, i) in [inboxContainer, archiveContainer]: {
  name: guid(account.id, c, 'payment-processor', roleIds.storageBlobDataContributor)
  scope: containers[i]
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds.storageBlobDataContributor)
    principalId: processorPrincipalId
    principalType: 'ServicePrincipal'
  }
}]

resource deployerGrant 'Microsoft.Authorization/roleAssignments@2022-04-01' = if (!empty(deployerPrincipalId)) {
  name: guid(account.id, inboxContainer, deployerPrincipalId, roleIds.storageBlobDataContributor)
  scope: containers[0]
  properties: {
    roleDefinitionId: subscriptionResourceId('Microsoft.Authorization/roleDefinitions', roleIds.storageBlobDataContributor)
    principalId: deployerPrincipalId
    principalType: deployerPrincipalType
  }
}

output accountName string = account.name
output blobEndpoint string = account.properties.primaryEndpoints.blob
output inboxContainer string = inboxContainer
output archiveContainer string = archiveContainer
