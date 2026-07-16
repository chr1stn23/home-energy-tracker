package com.chrisdev.usage_service.client;

import com.chrisdev.usage_service.dto.UserBatchRequest;
import com.chrisdev.usage_service.dto.UserDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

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

    public List<UserDto> getUsersByIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }

        List<UserDto> users = restClient.post()
                .uri("/batch")
                .body(new UserBatchRequest(userIds))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });

        return users != null ? users : List.of();
    }
}
