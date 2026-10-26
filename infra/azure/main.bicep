targetScope = 'resourceGroup'

@description('Azure region for the new, isolated MediCare demo resources.')
param location string = 'malaysiawest'

@description('Stable project/environment label used when deriving globally unique resource names.')
param environmentName string = 'medicare-demo'

var resourceToken = uniqueString(subscription().id, resourceGroup().id, location, environmentName)
var storageAccountName = 'azst${resourceToken}'
var mediaContainerName = 'azbl${resourceToken}'
var registryName = 'azcr${resourceToken}'
var managedIdentityName = 'azmi${resourceToken}'
var containerEnvironmentName = 'azca${resourceToken}'
var projectTags = {
  application: 'MediCare'
  environment: 'demo'
  managedBy: 'Bicep'
}

// LRS + Hot is the low-cost starting point for small demo uploads.
// Public network access only exposes the HTTPS endpoint; the container is private
// and Shared Key authentication is disabled. App data access uses managed identity.
resource mediaStorage 'Microsoft.Storage/storageAccounts@2025-01-01' = {
  name: storageAccountName
  location: location
  tags: projectTags
  sku: {
    name: 'Standard_LRS'
  }
  kind: 'StorageV2'
  properties: {
    accessTier: 'Hot'
    allowBlobPublicAccess: false
    allowSharedKeyAccess: false
    supportsHttpsTrafficOnly: true
    minimumTlsVersion: 'TLS1_2'
    publicNetworkAccess: 'Enabled'
    encryption: {
      keySource: 'Microsoft.Storage'
      services: {
        blob: {
          enabled: true
        }
      }
    }
  }
}

resource blobService 'Microsoft.Storage/storageAccounts/blobServices@2025-01-01' existing = {
  parent: mediaStorage
  name: 'default'
}

resource mediaContainer 'Microsoft.Storage/storageAccounts/blobServices/containers@2025-01-01' = {
  parent: blobService
  name: mediaContainerName
  properties: {
    publicAccess: 'None'
  }
}

resource registry 'Microsoft.ContainerRegistry/registries@2025-04-01' = {
  name: registryName
  location: location
  tags: projectTags
  sku: {
    name: 'Basic'
  }
  properties: {
    adminUserEnabled: false
    anonymousPullEnabled: false
    publicNetworkAccess: 'Enabled'
    policies: {
      azureADAuthenticationAsArmPolicy: {
        status: 'enabled'
      }
    }
  }
}

resource appIdentity 'Microsoft.ManagedIdentity/userAssignedIdentities@2024-11-30' = {
  name: managedIdentityName
  location: location
  tags: projectTags
}

// Container Apps Consumption is scale-to-zero capable. Disabling environment log
// retention avoids provisioning a Log Analytics workspace for this student demo;
// live console logs remain available while debugging a running revision.
resource containerEnvironment 'Microsoft.App/managedEnvironments@2025-01-01' = {
  name: containerEnvironmentName
  location: location
  tags: projectTags
  properties: {
    appLogsConfiguration: {
      destination: 'none'
    }
    zoneRedundant: false
  }
}

var storageBlobDataContributorRoleId = subscriptionResourceId(
  'Microsoft.Authorization/roleDefinitions',
  'ba92f5b4-2d11-453d-a403-e96b0029c9fe'
)
var acrPullRoleId = subscriptionResourceId(
  'Microsoft.Authorization/roleDefinitions',
  '7f951dda-4ed3-4680-a7ca-43fe172d538d'
)

// Role-assignment resource names must be GUIDs by Azure API contract.
resource mediaWriterRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(mediaContainer.id, appIdentity.id, storageBlobDataContributorRoleId)
  scope: mediaContainer
  properties: {
    principalId: appIdentity.properties.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: storageBlobDataContributorRoleId
  }
}

resource registryPullRole 'Microsoft.Authorization/roleAssignments@2022-04-01' = {
  name: guid(registry.id, appIdentity.id, acrPullRoleId)
  scope: registry
  properties: {
    principalId: appIdentity.properties.principalId
    principalType: 'ServicePrincipal'
    roleDefinitionId: acrPullRoleId
  }
}

output resourceToken string = resourceToken
output storageAccountName string = mediaStorage.name
output storageAccountUrl string = 'https://${mediaStorage.name}.blob.${environment().suffixes.storage}'
output mediaContainerName string = mediaContainer.name
output registryName string = registry.name
output registryLoginServer string = registry.properties.loginServer
output managedIdentityName string = appIdentity.name
output containerEnvironmentName string = containerEnvironment.name
