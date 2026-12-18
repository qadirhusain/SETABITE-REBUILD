package com.setabite.backend.mail;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AppProperties props;

    /** Register/verification OTP: fail hone par user ko batana zaroori hai, isliye error throw karta hai. */
    public void sendOtp(String to, String name, String otp, int validMinutes) {
        String text = "Hi " + name + ",\n\nAapka OTP hai: " + otp
                + "\nYeh " + validMinutes + " minute tak valid hai.\n\n"
                + "Agar aapne register nahi kiya toh ignore karein.";
        try {
            deliver(to, "SETABITE - Email verification OTP", text, "OTP: " + otp);
        } catch (MailException e) {
            log.error("Email bhejne mein error", e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Email nahi bhej paaye, thodi der baad try karo");
        }
    }

    /** Background mein: response turant jaata hai, aur fail hone par bhi bahar kuch pata nahi chalta. */
    @Async
    public void sendPasswordResetOtp(String to, String name, String otp, int validMinutes) {
        String text = "Hi " + name + ",\n\nPassword reset ka OTP hai: " + otp
                + "\nYeh " + validMinutes + " minute tak valid hai.\n\n"
                + "Agar aapne password reset nahi manga toh ignore karein, aapka password safe hai.";
        safeDeliver(to, "SETABITE - Password reset OTP", text, "OTP: " + otp);
    }

    @Async
    public void sendPasswordChangedNotice(String to, String name) {
        String text = "Hi " + name + ",\n\nAapka SETABITE password abhi badla gaya hai aur "
                + "sabhi devices se logout kar diya gaya hai.\n\n"
                + "Agar yeh aapne nahi kiya, toh turant support se sampark karein.";
        safeDeliver(to, "SETABITE - Aapka password badal gaya", text, "(password changed notice)");
    }

    private void safeDeliver(String to, String subject, String text, String devHint) {
        try {
            deliver(to, subject, text, devHint);
        } catch (Exception e) {
            log.error("Background email fail hui (to: {}, subject: {})", to, subject, e);
        }
    }

    private void deliver(String to, String subject, String text, String devHint) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();

        if (sender == null || !props.getMail().isEnabled()) {
            log.warn("[DEV MAIL] To: {} | Subject: {} | {}", to, subject, devHint);
            return;
        }

        SimpleMailMessage msg = new SimpleMailMessage();
        String from = props.getMail().getFrom();
        if (from != null && !from.isBlank()) {
            msg.setFrom(from);
        }
        msg.setTo(to);
        msg.setSubject(subject);
        msg.setText(text);
        sender.send(msg);
    }

    @Async
    public void sendNotification(String to, String name, String subject, String message) {
        String text = "Hi " + name + ",\n\n" + message
                + "\n\nPoori detail ke liye SETABITE mein login karke Notifications dekho.";
        safeDeliver(to, "SETABITE - " + subject, text, message);
    }
}