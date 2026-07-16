package com.chrisdev.alert_service.service;

import com.chrisdev.alert_service.entity.Alert;
import com.chrisdev.alert_service.repository.AlertRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class EmailServiceTest {

    private static final String TO = "user@example.com";
    private static final String SUBJECT = "Energy Usage Alert for User 1";
    private static final String BODY = "Alert: High usage\nThreshold: 100.0\nEnergy Consumed: 150.0";
    private static final Long USER_ID = 1L;

    @Mock
    private JavaMailSender mailSender;
    @Mock
    private AlertRepository alertRepository;
    @InjectMocks
    private EmailService emailService;

    @Test
    void shouldSendEmailAndSaveAlertAsSent_whenSendingSucceeds() {
        emailService.sendEmail(TO, SUBJECT, BODY, USER_ID);

        ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());

        SimpleMailMessage sentMessage = messageCaptor.getValue();
        assertThat(sentMessage.getTo()).containsExactly(TO);
        assertThat(sentMessage.getFrom()).isEqualTo("noreply@chrisdev.com");
        assertThat(sentMessage.getSubject()).isEqualTo(SUBJECT);
        assertThat(sentMessage.getText()).isEqualTo(BODY);

        ArgumentCaptor<Alert> alertCaptor = ArgumentCaptor.forClass(Alert.class);
        verify(alertRepository).saveAndFlush(alertCaptor.capture());

        Alert savedAlert = alertCaptor.getValue();
        assertThat(savedAlert.isSent()).isTrue();
        assertThat(savedAlert.getUserId()).isEqualTo(USER_ID);
        assertThat(savedAlert.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldSaveAlertAsNotSent_whenMailSendingThrowsException() {
        doThrow(new MailSendException("SMTP server unavailable"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        emailService.sendEmail(TO, SUBJECT, BODY, USER_ID);

        ArgumentCaptor<Alert> alertCaptor = ArgumentCaptor.forClass(Alert.class);
        verify(alertRepository).saveAndFlush(alertCaptor.capture());

        Alert savedAlert = alertCaptor.getValue();
        assertThat(savedAlert.isSent()).isFalse();
        assertThat(savedAlert.getUserId()).isEqualTo(USER_ID);
    }
}
