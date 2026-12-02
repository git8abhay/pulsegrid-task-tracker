package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WelcomeEmailServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void usesResendHttpsApiFirstWhenResendApiKeyIsConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        WelcomeEmailService service = spy(new WelcomeEmailService(provider));
        ReflectionTestUtils.setField(service, "resendApiKey", "re_test_123456");
        ReflectionTestUtils.setField(service, "resendFromEmail", "PulseGrid <onboarding@resend.dev>");
        ReflectionTestUtils.setField(service, "mailUsername", "noreply@pulsegrid.io");
        ReflectionTestUtils.setField(service, "mailPassword", "app-secret");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://frontend-gilt-tau-59.vercel.app");
        doNothing().when(service).sendViaResend(anyString(), anyString());

        WelcomeEmailService.WelcomeEmailResult result =
                service.sendWelcomeEmail(sampleUser(), "Pulse@7391", "Abhay Chauhan");

        assertThat(result.emailSent()).isTrue();
        assertThat(result.message()).contains("ria@pulsegrid.io");
        verify(service).sendViaResend(anyString(), anyString());
        verifyNoInteractions(mailSender);
    }

    @Test
    @SuppressWarnings("unchecked")
    void returnsEmailSentFalseWhenNeitherResendNorSmtpIsConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        WelcomeEmailService service = new WelcomeEmailService(provider);
        ReflectionTestUtils.setField(service, "mailUsername", "");
        ReflectionTestUtils.setField(service, "mailPassword", "");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://frontend-gilt-tau-59.vercel.app");

        User newUser = sampleUser();
        WelcomeEmailService.WelcomeEmailResult result =
                service.sendWelcomeEmail(newUser, "Pulse@7391", "Abhay Chauhan");

        assertThat(result.emailSent()).isFalse();
        assertThat(result.message()).contains("Email delivery is not configured");
        verifyNoInteractions(mailSender);
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendsHtmlWelcomeEmailWhenSmtpIsConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getDefaultInstance(new Properties())));
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        WelcomeEmailService service = new WelcomeEmailService(provider);
        ReflectionTestUtils.setField(service, "mailUsername", "noreply@pulsegrid.io");
        ReflectionTestUtils.setField(service, "mailPassword", "app-secret");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://frontend-gilt-tau-59.vercel.app/");

        User newUser = sampleUser();
        WelcomeEmailService.WelcomeEmailResult result =
                service.sendWelcomeEmail(newUser, "Pulse@7391", "Abhay Chauhan");

        assertThat(result.emailSent()).isTrue();
        assertThat(result.message()).contains("ria@pulsegrid.io");
        verify(mailSender).send(any(MimeMessage.class));

        String html = service.buildHtmlBody(newUser, "Pulse@7391", "Abhay Chauhan", service.buildLoginUrl());
        assertThat(html).contains("Abhay Chauhan", "MEMBER", "https://frontend-gilt-tau-59.vercel.app/login", "ria@pulsegrid.io", "Pulse@7391");
    }

    @Test
    @SuppressWarnings("unchecked")
    void handlesTransientMailSendFailureGracefullyWithoutThrowing() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getDefaultInstance(new Properties())));
        doThrow(new MailSendException("SMTP unreachable")).when(mailSender).send(any(MimeMessage.class));
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        WelcomeEmailService service = new WelcomeEmailService(provider);
        ReflectionTestUtils.setField(service, "mailUsername", "noreply@pulsegrid.io");
        ReflectionTestUtils.setField(service, "mailPassword", "app-secret");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://frontend-gilt-tau-59.vercel.app");

        WelcomeEmailService.WelcomeEmailResult result =
                service.sendWelcomeEmail(sampleUser(), "Pulse@7391", "Abhay Chauhan");

        assertThat(result.emailSent()).isFalse();
        assertThat(result.message()).contains("failed");
    }

    private User sampleUser() {
        return User.builder()
                .id(UUID.randomUUID())
                .email("ria@pulsegrid.io")
                .fullName("Ria Sharma")
                .role(Role.MEMBER)
                .avatarColor("#0D9488")
                .build();
    }
}
