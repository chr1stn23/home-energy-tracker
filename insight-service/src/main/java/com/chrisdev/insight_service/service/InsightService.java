package com.chrisdev.insight_service.service;

import com.chrisdev.insight_service.client.UsageClient;
import com.chrisdev.insight_service.dto.DeviceDto;
import com.chrisdev.insight_service.dto.InsightDto;
import com.chrisdev.insight_service.dto.UsageDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class InsightService {

    private static final int USAGE_PERIOD_DAYS = 3;

    private final UsageClient usageClient;
    private final ChatClient chatClient;

    public InsightService(UsageClient usageClient, ChatClient chatClient) {
        this.usageClient = usageClient;
        this.chatClient = chatClient;
    }

    public InsightDto getSavingTips(Long userId) {
        final UsageDto usageData = getUsageData(userId);
        final double totalEnergyUsage = calculateTotalUsage(usageData);

        log.info("Requesting saving tips for user {}. Total usage: {}",
                userId, totalEnergyUsage);

        final String responseText = callAi(buildSavingTipsPrompt(totalEnergyUsage));

        return buildInsight(userId, responseText, totalEnergyUsage);
    }

    public InsightDto getOverview(Long userId) {
        final UsageDto usageData = getUsageData(userId);
        final double totalEnergyUsage = calculateTotalUsage(usageData);

        log.info("Requesting usage overview for user {}. Usage data: {}",
                userId, usageData);

        final String responseText = callAi(buildOverviewPrompt(usageData));

        return buildInsight(userId, responseText, totalEnergyUsage);
    }

    private UsageDto getUsageData(Long userId) {
        return usageClient.getXDaysUsageForUser(userId, USAGE_PERIOD_DAYS);
    }

    private double calculateTotalUsage(UsageDto usageData) {
        return usageData.devices().stream()
                .mapToDouble(DeviceDto::energyConsumed)
                .sum();
    }

    private String buildSavingTipsPrompt(double totalEnergyUsage) {
        return """
                This is my total consumption for the past %d days.
                How can I reduce my energy consumption?
                How does it compare to average households?
                Total energy used:
                %.2f
                """.formatted(USAGE_PERIOD_DAYS, totalEnergyUsage);
    }

    private String buildOverviewPrompt(UsageDto usageData) {
        return """
                Analyse the following energy usage data and provide a concise overview with actionable insights.
                This data is the aggregate data for the past %d days.
                Usage Data:
                %s
                """.formatted(USAGE_PERIOD_DAYS, usageData);
    }

    private String callAi(String promptContent) {
        return chatClient.prompt()
                .user(promptContent)
                .call()
                .content();
    }

    private InsightDto buildInsight(Long userId, String tips, double totalEnergyUsage) {
        return InsightDto.builder()
                .userId(userId)
                .tips(tips)
                .energyUsage(totalEnergyUsage)
                .build();
    }
}
