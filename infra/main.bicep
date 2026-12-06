// main.bicep (NIS-25): the Azure environment of the utility portal demo, deployed by `azd provision`.
// Subscription scope: it creates the resource group, a subscription budget that outlives `azd down`, and
// everything else through resources.bicep. How each service signs in to each resource: ADR-009.
//
// Secrets: the Postgres passwords arrive as @secure() params (azd: secretOrRandomPassword, main.parameters.json)
// and go only into Key Vault. No output holds a key, a password or a connection string.
targetScope = 'subscription'

@minLength(1)
@maxLength(20)
@description('azd environment name, e.g. demo. The resource group is rg-upd-app-<name>: the app- prefix keeps it clear of rg-upd-dev (NIS-33\'s dev Service Bus, which azd down must never take).')
param environmentName string

@minLength(1)
@description('Region for every resource (azd env AZURE_LOCATION). eastus2, as the dev namespace.')
param location string

@description('Object id of whoever runs azd (azd fills AZURE_PRINCIPAL_ID): Key Vault Secrets Officer, and Blob Data Contributor on the inbox to drop test files. Empty: no deployer roles.')
param principalId string = ''

@description('User or ServicePrincipal (the NIS-28 pipeline).')
@allowed(['User', 'ServicePrincipal'])
param principalType string = 'User'

@minLength(3)
@description('Budget alert email (azd env BUDGET_EMAIL). Never committed. Empty fails the deploy, so no budget alerts no one.')
param budgetEmail string

@description('Monthly budget in the billing currency, for the subscription and for the resource group (John, 2026-12-06).')
param budgetAmount int = 25

@description('First day of the budget period. Budgets need the first of a month.')
param budgetStartDate string = utcNow('yyyy-MM-01')

@secure()
param postgresAdminPassword string
@secure()
param accountDbPassword string
@secure()
param cisDbPassword string
@secure()
param paymentDbPassword string

@description('Identity settings the services read (NIS-26 fills them from Entra). Empty until then: the real images fail fast without them, on purpose; the placeholders do not read them.')
param jwtIssuerUri string = ''
param jwtJwkSetUri string = ''
param cisTokenUri string = ''
param cisTokenScope string = ''

@description('azd sets SERVICE_<NAME>_RESOURCE_EXISTS after a deploy, so a re-provision keeps the deployed image instead of the placeholder.')
param accountServiceExists bool = false
param mockCisExists bool = false
param notificationWorkerExists bool = false
@description('The payment-processor job\'s image (azd env PAYMENT_PROCESSOR_IMAGE, written by NIS-28). Empty: the placeholder, which exits 0 and posts nothing, so set it before any provision once the real image exists.')
param paymentProcessorImage string = ''

@description('Replica bounds for the three apps. 0 until NIS-30 deploys the real images (cost; Operator seat), then 1: Kafka consumers must stay up.')
@minValue(0)
@maxValue(1)
param appMinReplicas int = 0

var tags = {
  'azd-env-name': environmentName
  project: 'utility-portal-demo'
}

resource rg 'Microsoft.Resources/resourceGroups@2024-03-01' = {
  name: 'rg-upd-app-${environmentName}'
  location: location
  tags: tags
}

module resources 'resources.bicep' = {
  name: 'resources'
  scope: rg
  params: {
    environmentName: environmentName
    location: location
    tags: tags
    principalId: principalId
    principalType: principalType
    budgetEmail: budgetEmail
    budgetAmount: budgetAmount
    budgetStartDate: budgetStartDate
    postgresAdminPassword: postgresAdminPassword
    accountDbPassword: accountDbPassword
    cisDbPassword: cisDbPassword
    paymentDbPassword: paymentDbPassword
    jwtIssuerUri: jwtIssuerUri
    jwtJwkSetUri: jwtJwkSetUri
    cisTokenUri: cisTokenUri
    cisTokenScope: cisTokenScope
    accountServiceExists: accountServiceExists
    mockCisExists: mockCisExists
    notificationWorkerExists: notificationWorkerExists
    paymentProcessorImage: paymentProcessorImage
    appMinReplicas: appMinReplicas
  }
}

// The subscription budget sees everything on the card that pays (the AccountSystem VM too) and stays after
// azd down, on purpose (Operator seat). A budget only emails; it never stops spend.
resource subscriptionBudget 'Microsoft.Consumption/budgets@2023-11-01' = {
  name: 'upd-demo-budget-subscription' // in the alert email: John filters on 'upd-demo-budget'
  properties: {
    category: 'Cost'
    amount: budgetAmount
    timeGrain: 'Monthly'
    timePeriod: {
      startDate: budgetStartDate
    }
    notifications: {
      actual50: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 50
        thresholdType: 'Actual'
        contactEmails: [budgetEmail]
      }
      actual100: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 100
        thresholdType: 'Actual'
        contactEmails: [budgetEmail]
      }
      forecast100: {
        enabled: true
        operator: 'GreaterThanOrEqualTo'
        threshold: 100
        thresholdType: 'Forecasted'
        contactEmails: [budgetEmail]
      }
    }
  }
}

// azd writes these into the environment (.azure/<env>/.env). Names and endpoints only.
output AZURE_LOCATION string = location
output AZURE_RESOURCE_GROUP string = rg.name
output AZURE_CONTAINER_REGISTRY_ENDPOINT string = resources.outputs.registryLoginServer
output AZURE_CONTAINER_REGISTRY_NAME string = resources.outputs.registryName
output AZURE_CONTAINER_APPS_ENVIRONMENT_NAME string = resources.outputs.containerAppsEnvironmentName
output AZURE_KEY_VAULT_NAME string = resources.outputs.keyVaultName
output AZURE_KEY_VAULT_ENDPOINT string = resources.outputs.keyVaultUri
output EVENTHUBS_KAFKA_BOOTSTRAP string = resources.outputs.kafkaBootstrap
output SERVICEBUS_NAMESPACE string = resources.outputs.serviceBusHost
output POSTGRES_HOST string = resources.outputs.postgresHost
output STORAGE_BLOB_ENDPOINT string = resources.outputs.blobEndpoint
output ACCOUNT_SERVICE_FQDN string = resources.outputs.accountServiceFqdn
output MOCK_CIS_FQDN string = resources.outputs.mockCisFqdn
output PAYMENT_PROCESSOR_JOB_NAME string = resources.outputs.paymentJobName
output PORTAL_HOSTNAME string = resources.outputs.portalHostname
