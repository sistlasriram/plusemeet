package com.pulsemeet.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Test
    void sendVerificationOtp_dispatchesEmail() {
        MailService mailService = new MailService(mailSender, "noreply@pulsemeet.local");
        mailService.sendVerificationOtp("alice@example.com", "Alice", "123456", 10);

        verify(mailSender).send(argThat((SimpleMailMessage msg) ->
                msg.getTo() != null
                        && msg.getTo()[0].equals("alice@example.com")
                        && msg.getText() != null
                        && msg.getText().contains("123456")
        ));
    }

    @Test
    void sendVerificationOtp_handlesSmtpFailureGracefully() {
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(SimpleMailMessage.class));
        MailService mailService = new MailService(mailSender, "noreply@pulsemeet.local");

        assertThatCode(() -> mailService.sendVerificationOtp("alice@example.com", "Alice", "123456", 10))
                .doesNotThrowAnyException();
        assertThat(new MailService(mailSender, "noreply@pulsemeet.local", "localhost").shouldFallbackOtpInApp()).isTrue();
        assertThat(new MailService(mailSender, "noreply@pulsemeet.local", "smtp.resend.com").shouldFallbackOtpInApp()).isFalse();
    }
}
