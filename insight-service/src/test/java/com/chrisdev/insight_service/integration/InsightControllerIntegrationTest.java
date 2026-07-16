package com.chrisdev.insight_service.integration;

import com.chrisdev.insight_service.dto.InsightDto;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import org.wiremock.spring.InjectWireMock;

import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@EnableWireMock({
        @ConfigureWireMock(name = "usage-service", baseUrlProperties = "usage.service.url")
})
@AutoConfigureTestRestTemplate
public class InsightControllerIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @InjectWireMock("usage-service")
    private WireMockServer usageServiceMock;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void getOverview_returnsInsightBaseOnRealUsageDataAndMockedAiResponse() {
        usageServiceMock.stubFor(get(urlPathEqualTo("/1"))
                .withQueryParam("days", equalTo("3"))
                .willReturn(okJson("""
                          {
                            "devices": [
                            {"name":  "fridge", "energyConsumed": 12.5},
                            {"name":  "tv", "energyConsumed": 3.2}
                            ]
                          }
                        """)));

        given(chatModel.getOptions())
                .willReturn(ChatOptions.builder().build());

        given(chatModel.call(any(Prompt.class)))
                .willReturn(new ChatResponse(List.of(
                        new Generation(new AssistantMessage("Reduce fridge usage during peak hours.")))));

        ResponseEntity<InsightDto> response =
                restTemplate.getForEntity("/api/v1/insights/overview/1", InsightDto.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().tips()).contains("fridge");
        assertThat(response.getBody().energyUsage()).isEqualTo(15.7);
        assertThat(response.getBody().userId()).isEqualTo(1L);

        usageServiceMock.verify(getRequestedFor(urlPathEqualTo("/1"))
                .withQueryParam("days", equalTo("3")));
    }

    @Test
    void getSavingTips_returns404OrErrorWhenUsageServiceFails() {
        usageServiceMock.stubFor(get(urlPathEqualTo("/99"))
                .willReturn(serverError()));

        ResponseEntity<String> response = restTemplate
                .getForEntity("/api/v1/insights/saving-tips/99", String.class);

        assertThat(response.getStatusCode().is5xxServerError()).isTrue();
    }
}
