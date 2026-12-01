package com.hotelhub.service;

import com.hotelhub.exception.ValidationException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
public class MailService {

    private final ObjectProvider<JavaMailSender> mail;
    private final String from;
    private final String username;

    public MailService(
            ObjectProvider<JavaMailSender> mail,
            @Value("${hotelhub.mail.from:hotedeplaza@gmail.com}") String from,
            @Value("${spring.mail.username:}") String username) {
        this.mail = mail;
        this.from = from;
        this.username = username;
    }

    public void send(String to, String subject, String text) {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null || username == null || username.isBlank()) {
            throw new ValidationException(
                    "The hotel cannot send email yet. Call +94741152614 and the desk will help you reset the password.",
                    Map.of("email", "The hotel cannot send email yet."));
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, false);
            sender.send(message);
        } catch (Exception ex) {
            throw new ValidationException(
                    "The verification code could not be emailed. Try again in a minute, or call +94741152614.",
                    Map.of("email", "The verification code could not be emailed."));
        }
    }
}
