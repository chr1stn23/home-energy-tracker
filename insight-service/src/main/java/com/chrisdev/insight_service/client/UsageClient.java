package com.chrisdev.insight_service.client;

import com.chrisdev.insight_service.dto.UsageDto;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class UsageClient {

    private final RestClient restClient;

    public UsageClient(RestClient usageRestClient) {
        this.restClient = usageRestClient;
    }

    public UsageDto getXDaysUsageForUser(Long userId, int days) {
        return restClient.get()
                .uri("/{userId}?days={days}", userId, days)
                .retrieve()
                .body(UsageDto.class);
    }
}
