package com.pulsemeet.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String mailHost;

    public MailService(JavaMailSender mailSender, String fromAddress) {
        this(mailSender, fromAddress, "");
    }

    @Autowired
    public MailService(
            JavaMailSender mailSender,
            @Value("${app.mail.from}") String fromAddress,
            @Value("${spring.mail.host:localhost}") String mailHost
    ) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.mailHost = mailHost != null ? mailHost.trim() : "";
    }

    public boolean shouldFallbackOtpInApp() {
        return "localhost".equalsIgnoreCase(mailHost) || "127.0.0.1".equals(mailHost);
    }

    public boolean sendVerificationOtp(String toEmail, String name, String otpCode, int expirationMinutes) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject("Murmur Email Verification Code");
        message.setText("""
                Hello %s,

                Your Murmur verification code is: %s

                This code expires in %d minutes. If you did not create an account, you can ignore this email.
                """.formatted(name, otpCode, expirationMinutes));

        try {
            mailSender.send(message);
            log.info("Verification OTP email dispatched");
            return true;
        } catch (MailException ex) {
            log.warn("SMTP dispatch unavailable ({}); verification email could not be sent externally", ex.getMessage());
            return false;
        }
    }

    public void sendUnreadDigest(String toEmail, String subject, String bodyText) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject(subject);
        message.setText(bodyText);

        try {
            mailSender.send(message);
            log.info("Missed message digest email dispatched");
        } catch (MailException ex) {
            log.warn("SMTP dispatch unavailable ({}); digest email skipped", ex.getMessage());
        }
    }
}
