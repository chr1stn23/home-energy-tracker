package com.chrisdev.alert_service.service;

import com.chrisdev.kafka.event.AlertingEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class AlertServiceTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private AlertService alertService;

    @Test
    void shouldBuildSubjectAndMessage_andDelegateToEmailService() {
        AlertingEvent event = AlertingEvent.builder()
                .userId(1L)
                .email("user@example.com")
                .message("High energy usage detected")
                .threshold(100.0)
                .energyConsumed(150.0)
                .build();

        alertService.energyUsageAlertEvent(event);

        ArgumentCaptor<String> toCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Long> userIdCaptor = ArgumentCaptor.forClass(Long.class);

        verify(emailService).sendEmail(
                toCaptor.capture(),
                subjectCaptor.capture(),
                messageCaptor.capture(),
                userIdCaptor.capture()
        );

        assertThat(toCaptor.getValue()).isEqualTo("user@example.com");
        assertThat(subjectCaptor.getValue()).contains("Energy Usage Alert for User 1");
        assertThat(messageCaptor.getValue())
                .contains("Alert: High energy usage detected")
                .contains("Threshold: 100.0")
                .contains("Energy Consumed: 150.0");
        assertThat(userIdCaptor.getValue()).isEqualTo(1L);
    }
}
