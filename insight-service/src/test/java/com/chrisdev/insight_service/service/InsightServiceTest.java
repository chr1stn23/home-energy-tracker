package com.chrisdev.insight_service.service;

import com.chrisdev.insight_service.client.UsageClient;
import com.chrisdev.insight_service.dto.DeviceDto;
import com.chrisdev.insight_service.dto.InsightDto;
import com.chrisdev.insight_service.dto.UsageDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class InsightServiceTest {

    @Mock
    private UsageClient usageClient;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;

    private InsightService insightService;

    private static final Long USER_ID = 1L;

    private InsightService newInsightService() {
        return new InsightService(usageClient, chatClient);
    }

    private UsageDto sampleUsageData() {
        return new UsageDto(USER_ID, List.of(
                new DeviceDto(1L, "fridge", null, null, 12.5),
                new DeviceDto(2L, "tv", null, null, 3.2)
        ));
    }

    private void stubChatClientToReturn(String aiResponse) {
        given(chatClient.prompt()).willReturn(requestSpec);
        given(requestSpec.user(anyString())).willReturn(requestSpec);
        given(requestSpec.call()).willReturn(callResponseSpec);
        given(callResponseSpec.content()).willReturn(aiResponse);
    }

    @Test
    void getSavingTips_returnsInsightWithAiTipsAndTotalUsage() {
        insightService = newInsightService();
        given(usageClient.getXDaysUsageForUser(USER_ID, 3)).willReturn(sampleUsageData());
        stubChatClientToReturn("Reduce standby power on your fridge.");

        InsightDto result = insightService.getSavingTips(USER_ID);

        assertThat(result.userId()).isEqualTo(USER_ID);
        assertThat(result.tips()).isEqualTo("Reduce standby power on your fridge.");
        assertThat(result.energyUsage()).isEqualTo(15.7);
    }

    @Test
    void getSavingTips_buildsPromptWithTotalUsageAndPeriod() {
        insightService = newInsightService();
        given(usageClient.getXDaysUsageForUser(USER_ID, 3)).willReturn(sampleUsageData());
        stubChatClientToReturn("some tips");

        insightService.getSavingTips(USER_ID);

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(promptCaptor.capture());

        assertThat(promptCaptor.getValue())
                .contains("total consumption for the past 3 days")
                .contains("15.70");
    }

    @Test
    void getOverview_returnsInsightWithAiTipsAndTotalUsage() {
        insightService = newInsightService();
        UsageDto usageData = sampleUsageData();
        given(usageClient.getXDaysUsageForUser(USER_ID, 3)).willReturn(usageData);
        stubChatClientToReturn("Your usage is above average.");

        InsightDto result = insightService.getOverview(USER_ID);

        assertThat(result.userId()).isEqualTo(USER_ID);
        assertThat(result.tips()).isEqualTo("Your usage is above average.");
        assertThat(result.energyUsage()).isEqualTo(15.7);
    }

    @Test
    void getOverview_buildsPromptContainingUsageData() {
        insightService = newInsightService();
        UsageDto usageData = sampleUsageData();
        given(usageClient.getXDaysUsageForUser(USER_ID, 3)).willReturn(usageData);
        stubChatClientToReturn("some overview");

        insightService.getOverview(USER_ID);

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(promptCaptor.capture());

        assertThat(promptCaptor.getValue())
                .contains("aggregate data for the past 3 days")
                .contains("fridge");
    }
}
