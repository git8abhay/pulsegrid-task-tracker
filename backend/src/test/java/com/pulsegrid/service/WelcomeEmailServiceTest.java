package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WelcomeEmailServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void sendsResendHttpsPayloadWithDefaultOnboardingSenderWhenApiKeyIsConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient boundClient = builder.build();

        WelcomeEmailService service = spy(new WelcomeEmailService(provider));
        ReflectionTestUtils.setField(service, "resendApiKey", "re_test_123456");
        ReflectionTestUtils.setField(service, "resendFromEmail", "");
        ReflectionTestUtils.setField(service, "mailUsername", "noreply@pulsegrid.io");
        ReflectionTestUtils.setField(service, "mailPassword", "app-secret");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://frontend-gilt-tau-59.vercel.app");
        doReturn(boundClient).when(service).buildResendClient();

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer re_test_123456"))
                .andExpect(jsonPath("$.from").value("PulseGrid <onboarding@resend.dev>"))
                .andExpect(jsonPath("$.to[0]").value("ria@pulsegrid.io"))
                .andExpect(jsonPath("$.subject").value("You've been added to PulseGrid — Workspace Login Credentials"))
                .andExpect(jsonPath("$.html", containsString("Pulse@7391")))
                .andExpect(jsonPath("$.html", containsString("https://frontend-gilt-tau-59.vercel.app/login?email=ria%40pulsegrid.io")))
                .andRespond(withSuccess("{\"id\":\"email_123\"}", MediaType.APPLICATION_JSON));

        WelcomeEmailService.WelcomeEmailResult result =
                service.sendWelcomeEmail(sampleUser(), "Pulse@7391", "Abhay Chauhan");

        assertThat(result.emailSent()).isTrue();
        assertThat(result.message()).contains("ria@pulsegrid.io");
        server.verify();
        verifyNoInteractions(mailSender);
    }

    @Test
    @SuppressWarnings("unchecked")
    void returnsEmailSentFalseGracefullyWhenResendReturnsNon2xxAndSmtpUnconfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient boundClient = builder.build();

        WelcomeEmailService service = spy(new WelcomeEmailService(provider));
        ReflectionTestUtils.setField(service, "resendApiKey", "re_test_bad");
        ReflectionTestUtils.setField(service, "resendFromEmail", "PulseGrid <onboarding@resend.dev>");
        ReflectionTestUtils.setField(service, "mailUsername", "");
        ReflectionTestUtils.setField(service, "mailPassword", "");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://frontend-gilt-tau-59.vercel.app");
        doReturn(boundClient).when(service).buildResendClient();

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.FORBIDDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"statusCode\":403,\"message\":\"You can only send testing emails to your own email address\"}"));

        WelcomeEmailService.WelcomeEmailResult result =
                service.sendWelcomeEmail(sampleUser(), "Pulse@7391", "Abhay Chauhan");

        assertThat(result.emailSent()).isFalse();
        assertThat(result.message()).contains("HTTPS welcome email delivery failed");
        server.verify();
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

        String html = service.buildHtmlBody(newUser, "Pulse@7391", "Abhay Chauhan", service.buildLoginUrl(newUser.getEmail()));
        assertThat(html).contains(
                "Abhay Chauhan",
                "MEMBER",
                "https://frontend-gilt-tau-59.vercel.app/login?email=ria%40pulsegrid.io",
                "ria@pulsegrid.io",
                "Pulse@7391"
        );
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
