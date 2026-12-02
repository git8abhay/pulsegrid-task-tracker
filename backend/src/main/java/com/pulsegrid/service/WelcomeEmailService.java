package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.HtmlUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Delivers HTML workspace onboarding credentials via HTTPS (Resend API) first when {@code RESEND_API_KEY}
 * is configured, falling back to SMTP ({@link JavaMailSender}) or graceful manual-sharing status when
 * email delivery is unconfigured or unreachable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WelcomeEmailService {

    private static final String SUBJECT = "You've been added to PulseGrid — Workspace Login Credentials";
    private static final String RESEND_EMAILS_URL = "https://api.resend.com/emails";

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.resend.api-key:}")
    private String resendApiKey;

    @Value("${app.resend.from-email:PulseGrid <onboarding@resend.dev>}")
    private String resendFromEmail;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${app.frontend-url:https://frontend-gilt-tau-59.vercel.app}")
    private String frontendUrl;

    public WelcomeEmailResult sendWelcomeEmail(User newUser, String rawPassword, String invitedByName) {
        String loginUrl = buildLoginUrl(newUser.getEmail());
        String htmlBody = buildHtmlBody(newUser, rawPassword, invitedByName, loginUrl);

        if (!isBlank(resendApiKey)) {
            try {
                sendViaResend(newUser.getEmail(), htmlBody);
                log.info("Sent PulseGrid welcome email via Resend HTTPS API to {}", newUser.getEmail());
                return new WelcomeEmailResult(
                        true,
                        "Welcome email with login credentials sent to " + newUser.getEmail() + "."
                );
            } catch (RestClientResponseException ex) {
                log.warn("Resend API failed ({}): {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
                if (isBlank(mailUsername) || isBlank(mailPassword)) {
                    return new WelcomeEmailResult(
                            false,
                            "User created, but HTTPS welcome email delivery failed. Please share credentials manually."
                    );
                }
            } catch (Exception ex) {
                log.warn("Resend HTTPS email delivery failed for {}: {}", newUser.getEmail(), ex.getMessage());
                if (isBlank(mailUsername) || isBlank(mailPassword)) {
                    return new WelcomeEmailResult(
                            false,
                            "User created, but HTTPS welcome email delivery failed. Please share credentials manually."
                    );
                }
            }
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || isBlank(mailUsername) || isBlank(mailPassword)) {
            log.info("Email delivery not configured (no RESEND_API_KEY or SMTP credentials); skipping welcome email for {}", newUser.getEmail());
            return new WelcomeEmailResult(
                    false,
                    "User created. Email delivery is not configured — copy and share login credentials manually."
            );
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mailUsername.trim());
            helper.setTo(newUser.getEmail());
            helper.setSubject(SUBJECT);
            helper.setText(htmlBody, true);

            mailSender.send(message);
            log.info("Sent PulseGrid welcome email via SMTP to {}", newUser.getEmail());
            return new WelcomeEmailResult(
                    true,
                    "Welcome email with login credentials sent to " + newUser.getEmail() + "."
            );
        } catch (Exception ex) {
            log.warn("Failed to send welcome email via SMTP to {}: {}", newUser.getEmail(), ex.getMessage());
            return new WelcomeEmailResult(
                    false,
                    "User created, but welcome email delivery failed. Please share credentials manually."
            );
        }
    }

    protected void sendViaResend(String recipientEmail, String htmlBody) {
        String from = isBlank(resendFromEmail) ? "PulseGrid <onboarding@resend.dev>" : resendFromEmail.trim();
        Map<String, Object> payload = Map.of(
                "from", from,
                "to", List.of(recipientEmail),
                "subject", SUBJECT,
                "html", htmlBody
        );

        buildResendClient()
                .post()
                .uri(RESEND_EMAILS_URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + resendApiKey.trim())
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    protected RestClient buildResendClient() {
        return RestClient.create();
    }

    String buildLoginUrl() {
        return buildLoginUrl(null);
    }

    String buildLoginUrl(String recipientEmail) {
        String base = frontendUrl == null ? "https://frontend-gilt-tau-59.vercel.app" : frontendUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return base + "/login";
        }
        String encodedEmail = URLEncoder.encode(recipientEmail.trim(), StandardCharsets.UTF_8);
        return base + "/login?email=" + encodedEmail;
    }

    String buildHtmlBody(User newUser, String rawPassword, String invitedByName, String loginUrl) {
        String safeName = HtmlUtils.htmlEscape(newUser.getFullName());
        String safeInviter = HtmlUtils.htmlEscape(invitedByName);
        String safeRole = HtmlUtils.htmlEscape(newUser.getRole().name());
        String safeEmail = HtmlUtils.htmlEscape(newUser.getEmail());
        String safePassword = HtmlUtils.htmlEscape(rawPassword);
        String safeLoginUrl = HtmlUtils.htmlEscape(loginUrl);

        return """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:24px;background-color:#FAF8F5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#1C1917;">
                  <div style="max-width:540px;margin:0 auto;background-color:#FFFFFF;border:1px solid #E7E2DA;border-radius:14px;overflow:hidden;">
                    <div style="padding:20px 24px;background-color:#F5F2EC;border-bottom:1px solid #E7E2DA;">
                      <div style="font-size:16px;font-weight:700;color:#1C1917;">PulseGrid</div>
                      <div style="font-size:12px;color:#57534E;margin-top:2px;">Agency Project &amp; Delivery Workspace</div>
                    </div>
                    <div style="padding:24px;">
                      <h1 style="margin:0 0 12px;font-size:18px;font-weight:600;color:#1C1917;">Welcome to PulseGrid, %s</h1>
                      <p style="margin:0 0 16px;font-size:14px;line-height:1.5;color:#44403C;">
                        <strong>%s</strong> has provisioned your PulseGrid workspace account with the role
                        <span style="display:inline-block;padding:2px 8px;border-radius:6px;background-color:#FEF3C7;color:#92400E;font-family:monospace;font-size:12px;font-weight:600;">%s</span>.
                      </p>
                      <div style="background-color:#FAF8F5;border:1px solid #E7E2DA;border-radius:10px;padding:14px 16px;margin-bottom:20px;">
                        <div style="font-size:11px;font-weight:600;text-transform:uppercase;letter-spacing:0.06em;color:#78716C;margin-bottom:8px;">Workspace Login Credentials</div>
                        <div style="font-size:13px;margin-bottom:6px;"><strong>Login URL:</strong> <a href="%s" style="color:#D97706;text-decoration:none;">%s</a></div>
                        <div style="font-size:13px;margin-bottom:6px;"><strong>Email:</strong> <code style="font-family:monospace;background:#F3EFE8;padding:2px 6px;border-radius:4px;">%s</code></div>
                        <div style="font-size:13px;"><strong>Initial Password:</strong> <code style="font-family:monospace;background:#F3EFE8;padding:2px 6px;border-radius:4px;">%s</code></div>
                      </div>
                      <a href="%s" style="display:inline-block;padding:10px 18px;background-color:#D97706;color:#FFFFFF;font-size:13px;font-weight:600;text-decoration:none;border-radius:8px;">
                        Sign in to PulseGrid
                      </a>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(
                safeName,
                safeInviter,
                safeRole,
                safeLoginUrl,
                safeLoginUrl,
                safeEmail,
                safePassword,
                safeLoginUrl
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record WelcomeEmailResult(boolean emailSent, String message) {
    }
}
