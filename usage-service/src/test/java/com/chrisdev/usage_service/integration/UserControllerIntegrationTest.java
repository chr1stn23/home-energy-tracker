package com.chrisdev.usage_service.integration;

import com.chrisdev.usage_service.testsupport.AbstractIntegrationTest;
import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

public class UserControllerIntegrationTest extends AbstractIntegrationTest {

    private static final Long USER_ID = 42L;
    private static final Long DEVICE_1 = 101L;
    private static final Long DEVICE_2 = 102L;
    @Autowired
    private InfluxDBClient influxDBClient;
    @Autowired
    private TestRestTemplate restTemplate;
    @LocalServerPort
    private int port;

    @BeforeEach
    void resetWireMock() {
        wireMockExtension.resetAll();
    }

    @Test
    void shouldReturnAggregatedConsumptionPerDeviceForUser() {
        Instant now = Instant.now();
        writeEnergyPoint(DEVICE_1, 12.5, now.minus(1, ChronoUnit.DAYS));
        writeEnergyPoint(DEVICE_1, 7.5, now.minus(2, ChronoUnit.HOURS));
        writeEnergyPoint(DEVICE_2, 30.0, now.minus(1, ChronoUnit.HOURS));

        wireMockExtension.stubFor(get(urlEqualTo("/api/v1/devices/user/" + USER_ID))
                .willReturn(okJson("""
                        [
                          {"id": %d, "name": "Smart Bulb", "type": "LIGHT", "location": "Kitchen", "userId": %d},
                          {"id": %d, "name": "Thermostat", "type": "THERMOSTAT", "location": "Living Room", "userId": %d}
                        ]
                        """.formatted(DEVICE_1, USER_ID, DEVICE_2, USER_ID))));

        ResponseEntity<String> response =
                restTemplate.getForEntity("http://localhost:" + port + "/api/v1/usage/" + USER_ID + "?days=3",
                        String.class);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).contains("\"userId\":" + USER_ID);
        // Dispositivo 1: 12.5 + 7.5 = 20.0 ; Dispositivo 2: 30.0
        assertThat(response.getBody()).contains("\"energyConsumed\":20.0");
        assertThat(response.getBody()).contains("\"energyConsumed\":30.0");

        wireMockExtension.verify(getRequestedFor(urlEqualTo("/api/v1/devices/user/" + USER_ID)));
    }

    @Test
    void shouldReturnEmptyListWhenUserHasNoDevices() {
        wireMockExtension.stubFor(get(urlEqualTo("/api/v1/devices/user/" + USER_ID))
                .willReturn(okJson("[]")));

        ResponseEntity<String> response =
                restTemplate.getForEntity("http://localhost:" + port + "/api/v1/usage/" + USER_ID,
                        String.class);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).contains("\"devices\":[]");
    }

    private void writeEnergyPoint(Long deviceId, double energyConsumed, Instant timestamp) {
        Point point = Point.measurement("energy_usage")
                .addTag("deviceId", String.valueOf(deviceId))
                .addField("energyConsumed", energyConsumed)
                .time(timestamp, WritePrecision.MS);
        influxDBClient.getWriteApiBlocking().writePoint(INFLUX_BUCKET, INFLUX_ORG, point);
    }
}
