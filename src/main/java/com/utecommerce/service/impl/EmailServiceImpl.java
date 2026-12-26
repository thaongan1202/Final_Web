package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.OtpType;
import com.utecommerce.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailServiceImpl implements EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    @Override
    public void sendOtpEmail(String toEmail, String fullName, String otpCode, OtpType otpType) {
        String actionLabel = switch (otpType) {
            case REGISTER -> "kích hoạt tài khoản";
            case FORGOT_PASSWORD -> "đặt lại mật khẩu";
            case CHANGE_EMAIL -> "xác nhận Gmail mới";
        };

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromEmail == null || fromEmail.isBlank() || fromEmail.contains("your_gmail")) {
            log.warn("Gmail SMTP chưa được cấu hình trong application-secret.yml! Mã OTP ({}) cho {} là: {}",
                    actionLabel, toEmail, otpCode);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(toEmail);
            message.setSubject("[UTECommerce] Mã OTP " + actionLabel);
            message.setText("Xin chào " + (fullName != null ? fullName : toEmail) + ",\n\n"
                    + "Mã OTP " + actionLabel + " trên sàn UTECommerce của bạn là: " + otpCode + "\n"
                    + "Mã có hiệu lực trong vòng 5 phút. Tuyệt đối không chia sẻ mã này cho người khác.\n\n"
                    + "Trân trọng,\nĐội ngũ UTECommerce");
            mailSender.send(message);
            log.info("Sent {} OTP email successfully to {}", otpType, toEmail);
        } catch (Exception ex) {
            log.error("Failed to send OTP email to {}", toEmail, ex);
            throw BusinessException.badRequest("Không thể gửi email OTP. Vui lòng kiểm tra cấu hình Gmail SMTP.");
        }
    }
}
