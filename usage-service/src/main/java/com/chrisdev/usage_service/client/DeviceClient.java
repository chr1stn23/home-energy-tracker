package com.chrisdev.usage_service.client;

import com.chrisdev.usage_service.dto.DeviceBatchRequest;
import com.chrisdev.usage_service.dto.DeviceDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class DeviceClient {

    private final RestClient restClient;

    public DeviceClient(
            RestClient.Builder builder,
            @Value("${device.service.url}") String baseUrl) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .build();
    }

    public List<DeviceDto> getDevicesByIds(List<Long> deviceIds) {
        if (deviceIds == null || deviceIds.isEmpty()) {
            return List.of();
        }

        List<DeviceDto> devices = restClient.post()
                .uri("/batch")
                .body(new DeviceBatchRequest(deviceIds))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });

        return devices != null ? devices : List.of();
    }

    public List<DeviceDto> getAllDevicesForUser(Long userId) {
        if (userId == null) return List.of();
        
        List<DeviceDto> devices = restClient.get()
                .uri("/user/{userId}", userId)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });

        return devices != null ? devices : List.of();
    }
}
