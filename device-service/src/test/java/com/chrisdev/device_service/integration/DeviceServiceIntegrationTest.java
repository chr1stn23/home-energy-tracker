package com.chrisdev.device_service.integration;

import com.chrisdev.device_service.dto.DeviceDto;
import com.chrisdev.device_service.entity.Device;
import com.chrisdev.device_service.exception.ErrorResponse;
import com.chrisdev.device_service.model.DeviceType;
import com.chrisdev.device_service.repository.DeviceRepository;
import com.chrisdev.device_service.testsupport.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

public class DeviceServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private DeviceRepository deviceRepository;

    @BeforeEach
    void setUp() {
        wireMockExtension.resetAll();
    }

    @Test
    void createDevice_viaRestApi_persistsAndReturnsDevice() {
        Long validUserId = 1L;
        wireMockExtension.stubFor(
                get(urlEqualTo("/api/v1/users/" + validUserId + "/exists"))
                        .willReturn(aResponse().withStatus(200))
        );

        DeviceDto request = DeviceDto.builder()
                .name("Smart Thermostat")
                .type(DeviceType.THERMOSTAT)
                .location("Living Room")
                .userId(validUserId)
                .build();

        ResponseEntity<DeviceDto> response =
                restTemplate.postForEntity("/api/v1/devices/create", request, DeviceDto.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().id()).isNotNull();
        assertThat(response.getBody().name()).isEqualTo("Smart Thermostat");
        assertThat(response.getBody().userId()).isEqualTo(validUserId);

        ResponseEntity<DeviceDto> loaded = restTemplate.getForEntity(
                "/api/v1/devices/{id}", DeviceDto.class, response.getBody().id());

        assertThat(loaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loaded.getBody()).isNotNull();
        assertThat(loaded.getBody().id()).isEqualTo(response.getBody().id());
        assertThat(loaded.getBody().name()).isEqualTo(response.getBody().name());
        assertThat(loaded.getBody().userId()).isEqualTo(response.getBody().userId());

        wireMockExtension.verify(
                getRequestedFor(urlEqualTo("/api/v1/users/" + validUserId + "/exists"))
        );
    }

    @Test
    void createDevice_whenUserDoesNotExist_returnsError() {
        Long invalidUserId = 999L;
        wireMockExtension.stubFor(
                get(urlEqualTo("/api/v1/users/" + invalidUserId + "/exists"))
                        .willReturn(aResponse().withStatus(404))
        );

        DeviceDto request = DeviceDto.builder()
                .name("Smart Speaker")
                .type(DeviceType.SPEAKER)
                .location("Kitchen")
                .userId(invalidUserId)
                .build();

        ResponseEntity<ErrorResponse> response =
                restTemplate.postForEntity("/api/v1/devices/create", request, ErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().error()).isEqualTo("Not Found");
        assertThat(response.getBody().message()).isEqualTo("User not found with id: " + invalidUserId);
        assertThat(response.getBody().path()).isEqualTo("/api/v1/devices/create");
    }

    @Test
    void saveDevice_viaRepository_roundTripsThroughMySql() {
        Device saved = deviceRepository.save(Device.builder()
                .name("Smart Bulb")
                .type(DeviceType.LIGHT)
                .location("Bedroom")
                .userId(10L)
                .build());

        assertThat(saved.getId()).isNotNull();

        Device fromDb = deviceRepository.findById(saved.getId()).orElseThrow();
        assertThat(fromDb.getName()).isEqualTo("Smart Bulb");
        assertThat(fromDb.getType()).isEqualTo(DeviceType.LIGHT);
        assertThat(fromDb.getLocation()).isEqualTo("Bedroom");
        assertThat(fromDb.getUserId()).isEqualTo(10L);
    }

    @Test
    void updateDevice_viaRestApi_persistsChanges() {
        Long userId = 3L;
        wireMockExtension.stubFor(
                get(urlEqualTo("/api/v1/users/" + userId + "/exists"))
                        .willReturn(aResponse().withStatus(200))
        );

        DeviceDto createRequest = DeviceDto.builder()
                .name("Old Light")
                .type(DeviceType.LIGHT)
                .location("Bedroom")
                .userId(userId)
                .build();

        ResponseEntity<DeviceDto> created = restTemplate.postForEntity("/api/v1/devices/create", createRequest,
                DeviceDto.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        Long deviceId = created.getBody().id();

        DeviceDto updateRequest = DeviceDto.builder()
                .id(deviceId)
                .name("Smart Lock")
                .type(DeviceType.LOCK)
                .location("Front Door")
                .userId(userId)
                .build();

        ResponseEntity<DeviceDto> updateResponse = restTemplate.exchange(
                "/api/v1/devices/{id}",
                HttpMethod.PUT,
                new HttpEntity<>(updateRequest),
                DeviceDto.class,
                deviceId
        );

        assertThat(updateResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updateResponse.getBody()).isNotNull();
        assertThat(updateResponse.getBody().name()).isEqualTo("Smart Lock");
        assertThat(updateResponse.getBody().type()).isEqualTo(DeviceType.LOCK);
        assertThat(updateResponse.getBody().location()).isEqualTo("Front Door");
    }

    @Test
    void deleteDevice_viaRestApi_removesDevice() {
        Long userId = 4L;
        wireMockExtension.stubFor(
                get(urlEqualTo("/api/v1/users/" + userId + "/exists"))
                        .willReturn(aResponse().withStatus(200))
        );

        DeviceDto createRequest = DeviceDto.builder()
                .name("Temporary Doorbell")
                .type(DeviceType.DOORBELL)
                .location("Gate")
                .userId(userId)
                .build();
        ResponseEntity<DeviceDto> created = restTemplate.postForEntity("/api/v1/devices/create", createRequest,
                DeviceDto.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).isNotNull();
        Long deviceId = created.getBody().id();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/api/v1/devices/{id}",
                HttpMethod.DELETE,
                null,
                Void.class,
                deviceId
        );

        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<ErrorResponse> response = restTemplate.exchange(
                "/api/v1/devices/{id}",
                HttpMethod.GET,
                null,
                ErrorResponse.class,
                deviceId
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().error()).isEqualTo("Not Found");
        assertThat(response.getBody().message()).contains("Device not found with id: " + deviceId);
        assertThat(response.getBody().path()).isEqualTo("/api/v1/devices/" + deviceId);
    }

    @Test
    void deleteDevice_whenDeviceDoesNotExist_returnsNotFound() {

        Long deviceId = 999L;

        ResponseEntity<ErrorResponse> response =
                restTemplate.exchange(
                        "/api/v1/devices/{id}",
                        HttpMethod.DELETE,
                        null,
                        ErrorResponse.class,
                        deviceId
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message())
                .isEqualTo("Device not found with id: " + deviceId);
    }

    @Test
    void getAllDevicesByUserId_returnsDevices() {

        Long userId = 15L;

        deviceRepository.save(Device.builder()
                .name("Light")
                .type(DeviceType.LIGHT)
                .location("Kitchen")
                .userId(userId)
                .build());

        deviceRepository.save(Device.builder()
                .name("Thermostat")
                .type(DeviceType.THERMOSTAT)
                .location("Living Room")
                .userId(userId)
                .build());

        deviceRepository.save(Device.builder()
                .name("Doorbell")
                .type(DeviceType.DOORBELL)
                .location("Garage")
                .userId(99L)
                .build());

        ResponseEntity<DeviceDto[]> response =
                restTemplate.getForEntity(
                        "/api/v1/devices/user/{userId}",
                        DeviceDto[].class,
                        userId
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).hasSize(2);

        assertThat(response.getBody())
                .extracting(DeviceDto::userId)
                .containsOnly(userId);
    }

    @Test
    void getAllDevicesByUserId_returnsEmptyList() {

        ResponseEntity<DeviceDto[]> response =
                restTemplate.getForEntity(
                        "/api/v1/devices/user/{userId}",
                        DeviceDto[].class,
                        999L
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody()).isEmpty();
    }

    @Test
    void createDevice_whenUserServiceReturnsServerError() {
        Long userId = 20L;
        wireMockExtension.stubFor(
                get(urlEqualTo("/api/v1/users/" + userId + "/exists"))
                        .willReturn(serverError())
        );

        DeviceDto request = DeviceDto.builder()
                .name("Thermostat")
                .type(DeviceType.THERMOSTAT)
                .location("Living Room")
                .userId(userId)
                .build();

        ResponseEntity<ErrorResponse> response =
                restTemplate.postForEntity(
                        "/api/v1/devices/create",
                        request,
                        ErrorResponse.class
                );

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
