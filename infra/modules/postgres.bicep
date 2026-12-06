// postgres.bicep (NIS-25): Azure Database for PostgreSQL Flexible Server, Burstable B1ms, database `utility`
// (docs/contracts/database.md). Password auth (ADR-009, John 2026-12-06): the admin password arrives
// @secure() and goes nowhere but the server and Key Vault (resources.bicep). The admin is NIS-34's bootstrap
// runner only; services never connect as it (ADR-005).
//
// Network: public, with the AllowAzureServices rule (0.0.0.0) so Container Apps can connect. A gap on the
// record (NOT DOING: no VNet); TLS is required (the server default, require_secure_transport on). A
// deployer-IP rule, if NIS-34 needs one, is NIS-34's.

param serverName string
param location string
param tags object

param adminLogin string = 'updadmin'
@secure()
param adminPassword string

param databaseName string = 'utility'

@description('Availability zone, or empty to let Azure pick. B1ms in eastus2 refused an unpinned create on 2026-12-06 (SkuNotAvailable).')
param availabilityZone string = ''

resource server 'Microsoft.DBforPostgreSQL/flexibleServers@2024-08-01' = {
  name: serverName
  location: location
  tags: tags
  sku: {
    name: 'Standard_B1ms'
    tier: 'Burstable'
  }
  properties: {
    version: '16'
    availabilityZone: empty(availabilityZone) ? null : availabilityZone
    administratorLogin: adminLogin
    administratorLoginPassword: adminPassword
    authConfig: {
      passwordAuth: 'Enabled'
      activeDirectoryAuth: 'Disabled'
    }
    storage: {
      storageSizeGB: 32
      autoGrow: 'Disabled'
    }
    backup: {
      backupRetentionDays: 7
      geoRedundantBackup: 'Disabled'
    }
    highAvailability: {
      mode: 'Disabled'
    }
    network: {
      publicNetworkAccess: 'Enabled'
    }
  }
}

resource database 'Microsoft.DBforPostgreSQL/flexibleServers/databases@2024-08-01' = {
  parent: server
  name: databaseName
  properties: {
    charset: 'UTF8'
    collation: 'en_US.utf8'
  }
}

resource allowAzure 'Microsoft.DBforPostgreSQL/flexibleServers/firewallRules@2024-08-01' = {
  parent: server
  name: 'AllowAllAzureServicesAndResourcesWithinAzureIps'
  properties: {
    startIpAddress: '0.0.0.0'
    endIpAddress: '0.0.0.0'
  }
}

output serverName string = server.name
output host string = server.properties.fullyQualifiedDomainName
output databaseName string = database.name
output adminLogin string = adminLogin
