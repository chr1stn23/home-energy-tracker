package com.chrisdev.usage_service.testsupport;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.InfluxDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class AbstractIntegrationTest {

    @Container
    public static final KafkaContainer KAFKA_CONTAINER =
            new KafkaContainer(DockerImageName.parse("apache/kafka:latest"));
    protected static final String INFLUX_BUCKET = "usage-bucket-test";
    protected static final String INFLUX_ORG = "usage-org-test";
    protected static final String INFLUX_TOKEN = "test-admin-token-123456789";
    @Container
    static final InfluxDBContainer<?> INFLUX_CONTAINER =
            new InfluxDBContainer<>(DockerImageName.parse("influxdb:2.9"))
                    .withBucket(INFLUX_BUCKET)
                    .withOrganization(INFLUX_ORG)
                    .withAdminToken(INFLUX_TOKEN);
    @RegisterExtension
    public static WireMockExtension wireMockExtension = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        // InfluxDB
        registry.add("influx.url", INFLUX_CONTAINER::getUrl);
        registry.add("influx.org", () -> INFLUX_ORG);
        registry.add("influx.bucket", () -> INFLUX_BUCKET);
        registry.add("influx.token", () -> INFLUX_TOKEN);

        // Kafka
        registry.add("spring.kafka.bootstrap-servers", KAFKA_CONTAINER::getBootstrapServers);
        registry.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
        registry.add("spring.kafka.consumer.group-id", () -> "usage-service");

        // Clients REST
        registry.add("device.service.url", () -> wireMockExtension.baseUrl() + "/api/v1/devices");
        registry.add("user.service.url", () -> wireMockExtension.baseUrl() + "/api/v1/users");

        //Scheduling disabled for tests
        registry.add("scheduling.enabled", () -> "false");
    }
}
