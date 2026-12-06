// apps.bicep (NIS-25): the Container Apps environment, the three services and the payment-processor job.
//
// - Logs go to Azure Monitor and a diagnostic setting sends them to Log Analytics: no workspace key is
//   ever read (Security and Risk seats; CI check 1a).
// - Each workload runs as its own user-assigned identity (AZURE_CLIENT_ID on every one, so
//   DefaultAzureCredential picks it), pulls from ACR with it, and reads its one Key Vault secret with it.
// - A password reaches a container only as a secret REFERENCE to Key Vault, never a value.
// - Env names are only those in each service's application.yml on main. A card that adds a name adds a
//   line here (NIS-17, NIS-18; NIS-60 for the Kafka sign-in).
// - Ingress: account-service and mock-cis are external (John 2026-12-06: APIM Consumption cannot reach
//   internal-only apps); the guard is each service's own JWT audience and role check (ADR-009).
// - Images: a placeholder until azd deploy (or NIS-28) puts the real one in; on re-provision the deployed
//   image is kept (the *Exists params).

param environmentName string
param location string
param tags object
param logAnalyticsWorkspaceId string
param appInsightsConnectionString string
param registryServer string

@description('Per workload name: {resourceId, clientId}.')
param identities object

@description('Per workload name: the Key Vault URI of its database password secret.')
param dbPasswordSecretUris object

param jdbcBase string
param kafkaBootstrap string
param blobEndpoint string
param inboxContainer string
param archiveContainer string

param jwtIssuerUri string
param jwtJwkSetUri string
param cisTokenUri string
param cisTokenScope string

param accountServiceExists bool
param mockCisExists bool
param notificationWorkerExists bool
@description('True once the job exists (azure.yaml preprovision hook, from a real check): a re-provision keeps its image (NIS-28 sets the real one) instead of the placeholder, which would exit 0 and post nothing (review F4).')
param paymentProcessorExists bool
param minReplicas int

// .NET 8 sample: listens on 8080, as the services do. The job placeholder exits 0.
var placeholderImage = 'mcr.microsoft.com/dotnet/samples:aspnetapp'
var placeholderJobImage = 'mcr.microsoft.com/k8se/quickstart-jobs:latest'

var common = [
  { name: 'APPLICATIONINSIGHTS_CONNECTION_STRING', value: appInsightsConnectionString }
  { name: 'JAVA_OPTS', value: '-XX:MaxRAMPercentage=70 -XX:+UseSerialGC' }
  { name: 'SEED', value: 'true' } // fixed for the database's life (NIS-16 review): flipping it crash-loops Flyway
]
var jwt = [
  { name: 'JWT_ISSUER_URI', value: jwtIssuerUri }
  { name: 'JWT_JWK_SET_URI', value: jwtJwkSetUri }
  { name: 'JWT_ROLE_CLAIM', value: 'roles' }
]
var dbSecret = 'db-password'

var apps = [
  {
    name: 'account-service'
    secrets: [{ name: dbSecret, keyVaultUrl: dbPasswordSecretUris['account-service'], identity: identities['account-service'].resourceId }]
    exists: accountServiceExists
    external: true
    env: concat(common, jwt, [
      { name: 'ACCOUNT_DB_URL', value: jdbcBase }
      { name: 'ACCOUNT_DB_USER', value: 'account_svc' }
      { name: 'ACCOUNT_DB_PASSWORD', secretRef: dbSecret }
      { name: 'KAFKA_BOOTSTRAP_SERVERS', value: kafkaBootstrap }
      { name: 'CIS_BASE_URL', value: 'http://mock-cis' } // in-environment name, never APIM
      { name: 'CIS_TOKEN_URI', value: cisTokenUri }
      { name: 'CIS_TOKEN_SCOPE', value: cisTokenScope }
    ])
  }
  {
    name: 'mock-cis'
    secrets: [{ name: dbSecret, keyVaultUrl: dbPasswordSecretUris['mock-cis'], identity: identities['mock-cis'].resourceId }]
    exists: mockCisExists
    external: true
    env: concat(common, jwt, [
      { name: 'CIS_DB_URL', value: jdbcBase }
      { name: 'CIS_DB_USER', value: 'cis_svc' }
      { name: 'CIS_DB_PASSWORD', secretRef: dbSecret }
    ])
  }
  {
    name: 'notification-worker'
    secrets: []
    exists: notificationWorkerExists
    external: false
    env: common
  }
]

resource environment 'Microsoft.App/managedEnvironments@2024-03-01' = {
  name: 'cae-upd-${environmentName}'
  location: location
  tags: tags
  properties: {
    appLogsConfiguration: {
      destination: 'azure-monitor'
    }
    workloadProfiles: [
      {
        name: 'Consumption'
        workloadProfileType: 'Consumption'
      }
    ]
  }
}

resource environmentLogs 'Microsoft.Insights/diagnosticSettings@2021-05-01-preview' = {
  name: 'to-log-analytics'
  scope: environment
  properties: {
    workspaceId: logAnalyticsWorkspaceId
    logs: [
      {
        categoryGroup: 'allLogs'
        enabled: true
      }
    ]
  }
}

resource deployed 'Microsoft.App/containerApps@2024-03-01' existing = [for a in apps: if (a.exists) {
  name: a.name
}]

resource app 'Microsoft.App/containerApps@2024-03-01' = [for (a, i) in apps: {
  name: a.name
  location: location
  tags: union(tags, { 'azd-service-name': a.name })
  identity: {
    type: 'UserAssigned'
    userAssignedIdentities: {
      '${identities[a.name].resourceId}': {}
    }
  }
  properties: {
    environmentId: environment.id
    workloadProfileName: 'Consumption'
    configuration: {
      activeRevisionsMode: 'Single'
      ingress: a.name == 'notification-worker' ? null : {
        external: a.external
        targetPort: 8080
        transport: 'auto'
        allowInsecure: false
      }
      registries: [
        {
          server: registryServer
          identity: identities[a.name].resourceId
        }
      ]
      secrets: a.secrets
    }
    template: {
      containers: [
        {
          name: 'main'
          image: a.exists ? deployed[i]!.properties.template.containers[0].image : placeholderImage
          resources: {
            cpu: json('0.5')
            memory: '1Gi'
          }
          env: concat(a.env, [{ name: 'AZURE_CLIENT_ID', value: identities[a.name].clientId }])
        }
      ]
      scale: {
        minReplicas: minReplicas
        maxReplicas: 1 // cost cap, and well inside B1ms connections (pool 5 each)
      }
    }
  }
}]

// The payment processor: started per file by the Logic App (NIS-29), with PAYMENT_FILE set on the run.
// Exit 0 = done, duplicate or no file; 1 = work left, a re-run finishes it (NIS-19 counsel 4). Container
// Apps retries any non-zero exit; with only 0 and 1 in the contract that is "retry on 1". A retry never
// posts twice: the run id comes from the file and the CIS answers DUPLICATE (Risk seat).
resource deployedJob 'Microsoft.App/jobs@2024-03-01' existing = if (paymentProcessorExists) {
  name: 'payment-processor'
}

resource paymentJob 'Microsoft.App/jobs@2024-03-01' = {
  name: 'payment-processor'
  location: location
  tags: tags
  identity: {
    type: 'UserAssigned'
    userAssignedIdentities: {
      '${identities['payment-processor'].resourceId}': {}
    }
  }
  properties: {
    environmentId: environment.id
    workloadProfileName: 'Consumption'
    configuration: {
      triggerType: 'Manual'
      replicaTimeout: 1800
      replicaRetryLimit: 1
      manualTriggerConfig: {
        parallelism: 1
        replicaCompletionCount: 1
      }
      registries: [
        {
          server: registryServer
          identity: identities['payment-processor'].resourceId
        }
      ]
      secrets: [
        {
          name: dbSecret
          keyVaultUrl: dbPasswordSecretUris['payment-processor']
          identity: identities['payment-processor'].resourceId
        }
      ]
    }
    template: {
      containers: [
        {
          name: 'main'
          image: paymentProcessorExists ? deployedJob!.properties.template.containers[0].image : placeholderJobImage
          resources: {
            cpu: json('0.5')
            memory: '1Gi'
          }
          env: concat(common, [
            { name: 'PAYMENT_DB_URL', value: jdbcBase } // direct 5432, never PgBouncer: Flyway on start (NIS-19 counsel 2)
            { name: 'PAYMENT_DB_USER', value: 'payment_svc' }
            { name: 'PAYMENT_DB_PASSWORD', secretRef: dbSecret }
            { name: 'KAFKA_BOOTSTRAP_SERVERS', value: kafkaBootstrap }
            { name: 'CIS_BASE_URL', value: 'http://mock-cis' }
            { name: 'CIS_TOKEN_URI', value: cisTokenUri }
            { name: 'CIS_TOKEN_SCOPE', value: cisTokenScope }
            { name: 'PAYMENT_SOURCE', value: 'blob' }
            { name: 'PAYMENT_STORAGE_ENDPOINT', value: blobEndpoint }
            { name: 'PAYMENT_INBOX_CONTAINER', value: inboxContainer }
            { name: 'PAYMENT_ARCHIVE_CONTAINER', value: archiveContainer }
            { name: 'AZURE_CLIENT_ID', value: identities['payment-processor'].clientId }
          ])
        }
      ]
    }
  }
}

output environmentName string = environment.name
output accountServiceFqdn string = app[0].properties.configuration.ingress.fqdn
output mockCisFqdn string = app[1].properties.configuration.ingress.fqdn
output paymentJobName string = paymentJob.name
