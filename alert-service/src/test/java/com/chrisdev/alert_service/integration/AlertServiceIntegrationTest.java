package com.chrisdev.alert_service.integration;

import com.chrisdev.alert_service.entity.Alert;
import com.chrisdev.alert_service.repository.AlertRepository;
import com.chrisdev.alert_service.testsupport.AbstractIntegrationTest;
import com.chrisdev.kafka.event.AlertingEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class AlertServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private KafkaTemplate<String, AlertingEvent> kafkaTemplate;

    @Autowired
    private AlertRepository alertRepository;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setUp() {
        reset(javaMailSender);
        alertRepository.deleteAll();
    }

    @Test
    void shouldConsumeEventAndAlert_WhenEmailSentSuccessfully() {
        doNothing().when(javaMailSender)
                .send(any(SimpleMailMessage.class));

        Long userId = 1L;
        AlertingEvent event = AlertingEvent.builder()
                .userId(userId)
                .email("user@example.com")
                .message("High energy usage detected")
                .threshold(100.0)
                .energyConsumed(150.0)
                .build();

        kafkaTemplate.send("energy-alerts", event);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            List<Alert> alerts = alertRepository.findAll();
            assertThat(alerts).hasSize(1);
            assertThat(alerts.getFirst().getUserId()).isEqualTo(userId);
            assertThat(alerts.getFirst().isSent()).isTrue();
        });

        verify(javaMailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void shouldPersistAlertAsFailed_whenEmailSendingThrowsException() {
        doThrow(new MailSendException("SMTP server unavailable"))
                .when(javaMailSender).send(any(SimpleMailMessage.class));

        Long userId = 2L;
        AlertingEvent event = AlertingEvent.builder()
                .userId(userId)
                .email("user@example.com")
                .message("High energy usage detected")
                .threshold(100.0)
                .energyConsumed(150.0)
                .build();

        kafkaTemplate.send("energy-alerts", event);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            List<Alert> alerts = alertRepository.findAll();
            assertThat(alerts).hasSize(1);
            assertThat(alerts.getFirst().getUserId()).isEqualTo(userId);
            assertThat(alerts.getFirst().isSent()).isFalse();
        });

        verify(javaMailSender).send(any(SimpleMailMessage.class));
    }
}
