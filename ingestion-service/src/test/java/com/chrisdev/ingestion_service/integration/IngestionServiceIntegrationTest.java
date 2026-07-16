package com.chrisdev.ingestion_service.integration;

import com.chrisdev.ingestion_service.dto.EnergyUsageDto;
import com.chrisdev.ingestion_service.testsupport.KafkaTestContainersBase;
import com.chrisdev.kafka.event.EnergyUsageEvent;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("test")
public class IngestionServiceIntegrationTest extends KafkaTestContainersBase {

    @Autowired
    private TestRestTemplate restTemplate;

    private Consumer<String, EnergyUsageEvent> testConsumer;

    @BeforeEach
    void setUp() {
        Map<String, Object> consumerProps = KafkaTestUtils.consumerProps(
                kafka.getBootstrapServers(), "test-group", false
        );
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JacksonJsonDeserializer.class);
        consumerProps.put(JacksonJsonDeserializer.TRUSTED_PACKAGES, "*");

        ConsumerFactory<String, EnergyUsageEvent> cf = new DefaultKafkaConsumerFactory<>(consumerProps);
        testConsumer = cf.createConsumer();

        testConsumer.subscribe(Collections.singletonList("energy-usage"));
    }

    @AfterEach
    void tearDown() {
        testConsumer.close();
    }

    @Test
    void ingestEnergyUsage_viaRestApi_sendsEventToKafka() {
        Instant now = Instant.now();
        EnergyUsageDto request = EnergyUsageDto.builder()
                .deviceId(42L)
                .energyConsumed(1.55)
                .timestamp(now)
                .build();

        ResponseEntity<Void> response = restTemplate
                .postForEntity("/api/v1/ingestion", request, Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ConsumerRecords<String, EnergyUsageEvent> records = KafkaTestUtils.getRecords(testConsumer);

        assertThat(records.count()).isEqualTo(1);

        EnergyUsageEvent publishedEvent = records.iterator().next().value();
        assertThat(publishedEvent.deviceId()).isEqualTo(request.deviceId());
        assertThat(publishedEvent.energyConsumed()).isEqualTo(request.energyConsumed());
        assertThat(publishedEvent.timestamp()).isEqualTo(request.timestamp());
    }
}
