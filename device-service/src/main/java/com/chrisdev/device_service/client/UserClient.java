package com.chrisdev.device_service.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class UserClient {

    private final RestClient restClient;

    public UserClient(
            RestClient.Builder builder,
            @Value("${user.service.url}") String baseUrl) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .build();
    }

    public boolean existsById(Long userId) {
        try {
            restClient.get()
                    .uri("/{id}/exists", userId)
                    .retrieve()
                    .toBodilessEntity();
            return true;

        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().equals(HttpStatus.NOT_FOUND)) {
                return false;
            }
            throw ex;
        }
    }
}
