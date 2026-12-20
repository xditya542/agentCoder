package com.agentcoder.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends the email OTP.
 *
 * Three modes, in this order:
 * 1. BREVO_API_KEY set  -> send over HTTPS via Brevo. This is the mode for
 *    deployment: free hosts such as Render block outbound SMTP ports
 *    (25/465/587), so Gmail SMTP times out there, but HTTPS (443) works.
 * 2. MAIL_USERNAME / MAIL_PASSWORD set -> send via Gmail SMTP (local laptop).
 * 3. Nothing set -> DEV MODE: the OTP is printed in the backend console so
 *    the flow can be tested before email is configured.
 *
 * If a configured mode fails, the error is logged but the OTP is NOT printed:
 * on a deployed server the console log must never contain a live OTP.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String username;
    private final String password;
    private final String from;
    private final String brevoApiKey;
    private final String brevoSender;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        @Value("${spring.mail.username:}") String username,
                        @Value("${spring.mail.password:}") String password,
                        @Value("${app.mail.from:}") String from,
                        @Value("${app.mail.brevo-api-key:}") String brevoApiKey,
                        @Value("${app.mail.brevo-sender:}") String brevoSender) {
        this.mailSenderProvider = mailSenderProvider;
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password.trim();
        this.from = from == null || from.isBlank() ? this.username : from.trim();
        this.brevoApiKey = brevoApiKey == null ? "" : brevoApiKey.trim();
        this.brevoSender = brevoSender == null || brevoSender.isBlank()
                ? this.from : brevoSender.trim();
    }

    public void sendOtp(String email, String otp) {
        String subject = "Your AgentCoder verification code";
        String text = "Your AgentCoder verification code is " + otp
                + ". It expires in 10 minutes.\n\n"
                + "If you did not create an AgentCoder account, ignore this email.";

        if (!brevoApiKey.isBlank()) {
            sendViaBrevo(email, subject, text);
        } else if (!username.isBlank() && !password.isBlank()) {
            sendViaSmtp(email, subject, text);
        } else {
            log.warn("DEV MODE: OTP for {} is {} - set BREVO_API_KEY (deploy) "
                    + "or MAIL_USERNAME/MAIL_PASSWORD (local) to send real email",
                    email, otp);
        }
    }

    private void sendViaBrevo(String email, String subject, String text) {
        try {
            String json = "{"
                    + "\"sender\":{\"name\":\"AgentCoder\",\"email\":\"" + escapeJson(brevoSender) + "\"},"
                    + "\"to\":[{\"email\":\"" + escapeJson(email) + "\"}],"
                    + "\"subject\":\"" + escapeJson(subject) + "\","
                    + "\"textContent\":\"" + escapeJson(text) + "\""
                    + "}";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(20))
                    .header("api-key", brevoApiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Verification OTP email sent to {} via Brevo", email);
            } else {
                log.error("Brevo could not send OTP email to {}: HTTP {} {}",
                        email, response.statusCode(), response.body());
            }
        } catch (Exception ex) {
            log.error("Could not send OTP email to {} via Brevo: {}", email, ex.getMessage());
        }
    }

    private void sendViaSmtp(String email, String subject, String text) {
        try {
            JavaMailSender mailSender = mailSenderProvider.getObject();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(email);
            message.setSubject(subject);
            message.setText(text);
            mailSender.send(message);
            log.info("Verification OTP email sent to {}", email);
        } catch (Exception ex) {
            log.error("Could not send OTP email to {}: {} - check MAIL_USERNAME/MAIL_PASSWORD "
                    + "(Gmail needs an App Password, not the normal password)",
                    email, ex.getMessage());
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
