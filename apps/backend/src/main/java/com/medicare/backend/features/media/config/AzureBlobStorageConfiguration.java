package com.medicare.backend.features.media.config;

import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

@Configuration
@ConditionalOnProperty(prefix = "app.media", name = "storage-provider", havingValue = "azure-blob")
public class AzureBlobStorageConfiguration {

    @Bean
    BlobContainerClient mediaBlobContainerClient(
            @Value("${app.media.azure.account-url}") String accountUrl,
            @Value("${app.media.azure.container}") String containerName) {
        URI endpoint = URI.create(accountUrl);
        String host = endpoint.getHost();
        if (!"https".equalsIgnoreCase(endpoint.getScheme())
                || host == null
                || !host.matches("[a-z0-9]{3,24}\\.blob\\.core\\.windows\\.net")
                || endpoint.getPort() != -1
                || endpoint.getRawUserInfo() != null
                || endpoint.getRawQuery() != null
                || endpoint.getRawFragment() != null
                || !(endpoint.getPath().isEmpty() || "/".equals(endpoint.getPath()))) {
            throw new IllegalStateException("Azure Blob Storage requires a valid HTTPS account URL");
        }
        if (containerName == null || !containerName.matches("[a-z0-9-]{3,63}")) {
            throw new IllegalStateException("Azure Blob Storage container name is invalid");
        }

        return new BlobServiceClientBuilder()
                .endpoint(endpoint.toString())
                .credential(new DefaultAzureCredentialBuilder().build())
                .buildClient()
                .getBlobContainerClient(containerName);
    }
}
