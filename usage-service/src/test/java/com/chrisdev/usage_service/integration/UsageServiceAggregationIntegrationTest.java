package com.chrisdev.usage_service.integration;

import com.chrisdev.kafka.event.AlertingEvent;
import com.chrisdev.kafka.event.EnergyUsageEvent;
import com.chrisdev.usage_service.service.UsageService;
import com.chrisdev.usage_service.testsupport.AbstractIntegrationTest;
import com.influxdb.client.InfluxDBClient;
import com.influxdb.query.FluxTable;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

public class UsageServiceAggregationIntegrationTest extends AbstractIntegrationTest {

    private static final Long DEVICE_ID = 555L;
    private static final Long USER_ID = 99L;
    private static final double ENERGY_CONSUMED = 500.0;
    private static final double USER_THRESHOLD = 100.0;
    @Autowired
    private UsageService usageService;
    @Autowired
    private KafkaTemplate<String, EnergyUsageEvent> energyUsageKafkaTemplate;
    @Autowired
    private InfluxDBClient influxDBClient;
    private Consumer<String, AlertingEvent> alertConsumer;

    @BeforeEach
    void setUp() {
        wireMockExtension.resetAll();

        Map<String, Object> consumerProps = KafkaTestUtils.consumerProps(
                KAFKA_CONTAINER.getBootstrapServers(), "test-alert-consumer", true);
        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JacksonJsonDeserializer.class);
        consumerProps.put(JacksonJsonDeserializer.TRUSTED_PACKAGES, "*");
        consumerProps.put(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, AlertingEvent.class.getName());

        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        alertConsumer = new KafkaConsumer<>(consumerProps);
        alertConsumer.subscribe(List.of("energy-alerts"));

        alertConsumer.poll(Duration.ofMillis(500));
    }

    @Test
    void shouldPublishAnAlertWhenConsumptionSurpassesThreshold() {
        EnergyUsageEvent event = new EnergyUsageEvent(DEVICE_ID, ENERGY_CONSUMED, Instant.now());

        energyUsageKafkaTemplate.send("energy-usage", event);

        String checkQuery = """
                from(bucket:"%s")
                |> range(start: -5m)
                |> filter(fn: (r) => r["_measurement"] == "energy_usage")
                |> filter(fn: (r) => r["deviceId"] == "%s")
                """.formatted(INFLUX_BUCKET, DEVICE_ID);

        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(300))
                .untilAsserted(() -> {
                    List<FluxTable> tables = influxDBClient.getQueryApi().query(checkQuery, INFLUX_ORG);
                    long recordCount = tables.stream().mapToLong(t -> t.getRecords().size()).sum();
                    assertThat(recordCount).isGreaterThanOrEqualTo(1);
                });

        wireMockExtension.stubFor(post(urlEqualTo("/api/v1/devices/batch"))
                .willReturn(okJson("""
                        [{"id": %d, "name": "Security Cam", "type": "CAMERA", "location": "Garage", "userId": %d}]
                        """.formatted(DEVICE_ID, USER_ID))));

        wireMockExtension.stubFor(post(urlEqualTo("/api/v1/users/batch"))
                .willReturn(okJson("""
                        [{"id": %d, "email": "user99@example.com", "alerting": true, "energyAlertingThreshold": %s}]
                        """.formatted(USER_ID, USER_THRESHOLD))));

        usageService.aggregateDeviceEnergyUsage();

        ConsumerRecords<String, AlertingEvent> records = KafkaTestUtils.getRecords(alertConsumer,
                Duration.ofSeconds(10));
        assertThat(records.count()).isGreaterThanOrEqualTo(1);

        ConsumerRecord<String, AlertingEvent> record = records.iterator().next();
        AlertingEvent alert = record.value();
        assertThat(alert.userId()).isEqualTo(USER_ID);
        assertThat(alert.energyConsumed()).isGreaterThanOrEqualTo(ENERGY_CONSUMED);
        assertThat(alert.threshold()).isEqualTo(USER_THRESHOLD);
        assertThat(alert.email()).isEqualTo("user99@example.com");
    }
}
