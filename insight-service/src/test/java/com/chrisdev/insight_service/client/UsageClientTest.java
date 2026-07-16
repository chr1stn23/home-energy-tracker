package com.chrisdev.insight_service.client;

import com.chrisdev.insight_service.dto.UsageDto;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class UsageClientTest {

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private UsageClient usageClient;

    @BeforeEach
    void setUp() {
        RestClient restClient = RestClient.builder()
                .baseUrl(wireMock.baseUrl())
                .build();
        usageClient = new UsageClient(restClient);
    }

    @Test
    void getXDaysUsageForUser_buildsCorrectUrlAndParsesResponse() {
        wireMock.stubFor(get(urlPathEqualTo("/1"))
                .withQueryParam("days", equalTo("3"))
                .willReturn(okJson("""
                        {
                            "devices": [
                                {"name":  "fridge", "energyConsumed": 12.5},
                                {"name":  "tv", "energyConsumed": 3.2}
                            ]
                        }
                        """)));

        UsageDto result = usageClient.getXDaysUsageForUser(1L, 3);

        assertThat(result.devices()).hasSize(2);
        assertThat(result.devices().getFirst().energyConsumed()).isEqualTo(12.5);

        wireMock.verify(getRequestedFor(urlPathEqualTo("/1"))
                .withQueryParam("days", equalTo("3")));
    }

    @Test
    void getXDaysUsageForUser_propagatesErrorOnServerFailure() {
        wireMock.stubFor(get(urlPathEqualTo("/1"))
                .willReturn(serverError()));

        assertThrows(HttpServerErrorException.class,
                () -> usageClient.getXDaysUsageForUser(1L, 3));
    }
}
