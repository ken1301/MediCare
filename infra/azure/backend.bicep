targetScope = 'resourceGroup'

@description('Use the same region as main.bicep.')
param location string = 'malaysiawest'

@description('Must match environmentName from main.bicep.')
param environmentName string = 'medicare-demo'

@description('Tag of an image already pushed to the private ACR.')
param containerImageTag string

@description('Public origin(s) allowed by the backend CORS policy. Use a comma-separated list; native React Native clients do not require CORS.')
param corsAllowedOrigins string = ''

@description('Neon JDBC URL, including sslmode=require.')
@secure()
param datasourceUrl string

@description('Container Apps minimum replicas. Keep at 0 to scale down outside a demo; use 1 temporarily during a live demo.')
@minValue(0)
@maxValue(1)
param minReplicas int = 0

@description('Neon database username.')
@secure()
param datasourceUsername string

@description('Neon database password.')
@secure()
param datasourcePassword string

@description('Upstash Redis hostname.')
param redisHost string

@description('Upstash Redis username (normally default).')
param redisUsername string = 'default'

@description('Upstash Redis password.')
@secure()
param redisPassword string

@description('Application JWT signing secret.')
@secure()
param jwtSecret string

@description('SMTP account used for email verification and password reset.')
@secure()
param mailUsername string

@description('SMTP password or app password.')
@secure()
param mailPassword string

var resourceToken = uniqueString(subscription().id, resourceGroup().id, location, environmentName)
var storageAccountName = 'azst${resourceToken}'
var mediaContainerName = 'azbl${resourceToken}'
var registryName = 'azcr${resourceToken}'
var managedIdentityName = 'azmi${resourceToken}'
var containerEnvironmentName = 'azca${resourceToken}'
var containerAppName = 'azapp${resourceToken}'

resource mediaStorage 'Microsoft.Storage/storageAccounts@2025-01-01' existing = {
  name: storageAccountName
}

resource registry 'Microsoft.ContainerRegistry/registries@2025-04-01' existing = {
  name: registryName
}

resource appIdentity 'Microsoft.ManagedIdentity/userAssignedIdentities@2024-11-30' existing = {
  name: managedIdentityName
}

resource containerEnvironment 'Microsoft.App/managedEnvironments@2025-01-01' existing = {
  name: containerEnvironmentName
}

resource backend 'Microsoft.App/containerApps@2025-01-01' = {
  name: containerAppName
  location: location
  tags: {
    application: 'MediCare'
    environment: 'demo'
    managedBy: 'Bicep'
  }
  identity: {
    type: 'UserAssigned'
    userAssignedIdentities: {
      '${appIdentity.id}': {}
    }
  }
  properties: {
    managedEnvironmentId: containerEnvironment.id
    configuration: {
      activeRevisionsMode: 'Single'
      registries: [
        {
          server: registry.properties.loginServer
          identity: appIdentity.id
        }
      ]
      secrets: [
        { name: 'db-url', value: datasourceUrl }
        { name: 'db-username', value: datasourceUsername }
        { name: 'db-password', value: datasourcePassword }
        { name: 'redis-password', value: redisPassword }
        { name: 'jwt-secret', value: jwtSecret }
        { name: 'mail-username', value: mailUsername }
        { name: 'mail-password', value: mailPassword }
      ]
      ingress: {
        external: true
        allowInsecure: false
        targetPort: 8080
        transport: 'auto'
      }
    }
    template: {
      containers: [
        {
          name: 'backend'
          image: '${registry.properties.loginServer}/medicare-backend:${containerImageTag}'
          resources: {
            cpu: json('0.5')
            memory: '1Gi'
          }
          env: [
            { name: 'SPRING_PROFILES_ACTIVE', value: 'prod' }
            { name: 'SPRING_DATASOURCE_URL', secretRef: 'db-url' }
            { name: 'SPRING_DATASOURCE_USERNAME', secretRef: 'db-username' }
            { name: 'SPRING_DATASOURCE_PASSWORD', secretRef: 'db-password' }
            { name: 'SPRING_DATA_REDIS_HOST', value: redisHost }
            { name: 'SPRING_DATA_REDIS_PORT', value: '6379' }
            { name: 'SPRING_DATA_REDIS_USERNAME', value: redisUsername }
            { name: 'SPRING_DATA_REDIS_PASSWORD', secretRef: 'redis-password' }
            { name: 'SPRING_DATA_REDIS_SSL_ENABLED', value: 'true' }
            { name: 'JWT_SECRET', secretRef: 'jwt-secret' }
            { name: 'SPRING_MAIL_USERNAME', secretRef: 'mail-username' }
            { name: 'SPRING_MAIL_PASSWORD', secretRef: 'mail-password' }
            { name: 'CORS_ALLOWED_ORIGINS', value: corsAllowedOrigins }
            { name: 'APP_FEATURE_AI_CHAT_ENABLED', value: 'false' }
            { name: 'APP_FEATURE_OCR_ENABLED', value: 'false' }
            { name: 'OCR_ENABLED', value: 'false' }
            { name: 'APP_MEDIA_STORAGE_PROVIDER', value: 'azure-blob' }
            { name: 'APP_MEDIA_AZURE_ACCOUNT_URL', value: 'https://${mediaStorage.name}.blob.${environment().suffixes.storage}' }
            { name: 'APP_MEDIA_AZURE_CONTAINER', value: mediaContainerName }
            { name: 'AZURE_CLIENT_ID', value: appIdentity.properties.clientId }
            { name: 'APP_SEED_QA_DEMO_ENABLED', value: 'false' }
            { name: 'JAVA_TOOL_OPTIONS', value: '-Xms128m -Xmx512m' }
          ]
          probes: [
            {
              type: 'Startup'
              httpGet: {
                path: '/api/v1/actuator/health/liveness'
                port: 8080
                scheme: 'HTTP'
              }
              timeoutSeconds: 5
              initialDelaySeconds: 60
              periodSeconds: 10
              failureThreshold: 10
            }
            {
              type: 'Readiness'
              httpGet: {
                path: '/api/v1/actuator/health/readiness'
                port: 8080
                scheme: 'HTTP'
              }
              timeoutSeconds: 5
              periodSeconds: 10
              failureThreshold: 3
            }
          ]
        }
      ]
      scale: {
        minReplicas: minReplicas
        maxReplicas: 1
        rules: [
          {
            name: 'http-requests'
            http: {
              metadata: {
                concurrentRequests: '50'
              }
            }
          }
        ]
      }
    }
  }
}

output backendFqdn string = backend.properties.configuration.ingress.fqdn
output backendUrl string = 'https://${backend.properties.configuration.ingress.fqdn}'
