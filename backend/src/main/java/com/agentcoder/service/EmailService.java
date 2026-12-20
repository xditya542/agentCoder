package com.agentcoder.service;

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
 * If MAIL_USERNAME / MAIL_PASSWORD are not set, the backend runs in
 * DEV MODE: the OTP is printed in the backend console so the flow can be
 * tested before Gmail is configured. If sending fails, the error is
 * logged and the OTP is printed in the console as a fallback, so a mail
 * problem never locks the user out during local development.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String username;
    private final String password;
    private final String from;

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        @Value("${spring.mail.username:}") String username,
                        @Value("${spring.mail.password:}") String password,
                        @Value("${app.mail.from:}") String from) {
        this.mailSenderProvider = mailSenderProvider;
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password.trim();
        this.from = from == null || from.isBlank() ? this.username : from.trim();
    }

    public void sendOtp(String email, String otp) {
        if (username.isBlank() || password.isBlank()) {
            log.warn("DEV MODE: OTP for {} is {} - set MAIL_USERNAME/MAIL_PASSWORD to send real email",
                    email, otp);
            return;
        }
        try {
            JavaMailSender mailSender = mailSenderProvider.getObject();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(email);
            message.setSubject("Your AgentCoder verification code");
            message.setText("Your AgentCoder verification code is " + otp
                    + ". It expires in 10 minutes.\n\n"
                    + "If you did not create an AgentCoder account, ignore this email.");
            mailSender.send(message);
            log.info("Verification OTP email sent to {}", email);
        } catch (Exception ex) {
            log.error("Could not send OTP email to {}: {}", email, ex.getMessage());
            log.warn("DEV MODE fallback: OTP for {} is {} - check MAIL_USERNAME/MAIL_PASSWORD "
                    + "(Gmail needs an App Password, not the normal password)", email, otp);
        }
    }
}
