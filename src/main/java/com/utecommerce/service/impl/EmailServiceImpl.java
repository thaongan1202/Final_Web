package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.OtpType;
import com.utecommerce.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class EmailServiceImpl implements EmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String fromEmail;
    private final String fromName;
    private final String brevoApiKey;

    public EmailServiceImpl(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ObjectMapper objectMapper,
            @Value("${utecommerce.mail.from-email:${spring.mail.username:}}") String fromEmail,
            @Value("${utecommerce.mail.from-name:UTECommerce}") String fromName,
            @Value("${utecommerce.mail.brevo-api-key:}") String brevoApiKey) {
        this.mailSenderProvider = mailSenderProvider;
        this.objectMapper = objectMapper;
        this.fromEmail = fromEmail == null ? "" : fromEmail.trim();
        this.fromName = fromName == null || fromName.isBlank() ? "UTECommerce" : fromName.trim();
        this.brevoApiKey = brevoApiKey == null ? "" : brevoApiKey.trim();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public void sendOtpEmail(String toEmail, String fullName, String otpCode, OtpType otpType) {
        String actionLabel = otpType == OtpType.REGISTER
                ? "kích hoạt tài khoản"
                : (otpType == OtpType.CHANGE_EMAIL ? "xác nhận đổi Gmail" : "đặt lại mật khẩu");

        String subject = "[UTECommerce] Mã OTP " + actionLabel;
        String bodyText = "Xin chào " + (fullName != null ? fullName : toEmail) + ",\n\n"
                + "Mã OTP " + actionLabel + " trên sàn UTECommerce của bạn là: " + otpCode + "\n"
                + "Mã có hiệu lực trong vòng 5 phút. Tuyệt đối không chia sẻ mã này cho người khác.\n\n"
                + "Trân trọng,\nĐội ngũ UTECommerce";

        // 1. Ưu tiên Brevo HTTPS API (cổng 443, không bị Render Free chặn như SMTP 587)
        if (!brevoApiKey.isBlank() && !"none".equalsIgnoreCase(brevoApiKey)
                && !"placeholder".equalsIgnoreCase(brevoApiKey)) {
            sendViaBrevoApi(toEmail, fullName, subject, bodyText);
            return;
        }

        // 2. Fallback: Gmail SMTP (có timeout 5s để không bao giờ treo request)
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromEmail.isBlank()
                || "none".equalsIgnoreCase(fromEmail)
                || "placeholder".equalsIgnoreCase(fromEmail)
                || fromEmail.contains("your_gmail")) {
            log.warn("Email chưa được cấu hình! Mã OTP ({}) cho {} là: {}", actionLabel, toEmail, otpCode);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(bodyText);
            mailSender.send(message);
            log.info("Sent {} OTP email via SMTP successfully to {}", otpType, toEmail);
        } catch (Exception ex) {
            log.error("Failed to send OTP email via SMTP to {}: {}", toEmail, ex.getMessage());
            throw BusinessException.badRequest(
                    "Không thể gửi email OTP qua SMTP (có thể server host đang chặn cổng 587). "
                            + "Vui lòng cấu hình BREVO_API_KEY để gửi qua HTTPS.");
        }
    }

    private void sendViaBrevoApi(String toEmail, String fullName, String subject, String bodyText) {
        try {
            String senderEmail = (!fromEmail.isBlank() && !"none".equalsIgnoreCase(fromEmail))
                    ? fromEmail
                    : "no-reply@utecommerce.vn";
            Map<String, Object> payload = Map.of(
                    "sender", Map.of("name", fromName, "email", senderEmail),
                    "to", List.of(Map.of("email", toEmail, "name", fullName != null ? fullName : toEmail)),
                    "subject", subject,
                    "textContent", bodyText
            );
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(8))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", brevoApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Brevo API returned HTTP {}: {}", response.statusCode(), response.body());
                throw BusinessException.badRequest("Không thể gửi email OTP qua Brevo API.");
            }
            log.info("Sent OTP email via Brevo HTTPS API successfully to {}", toEmail);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to send OTP email via Brevo API to {}", toEmail, ex);
            throw BusinessException.badRequest("Không thể gửi email OTP. Vui lòng thử lại sau.");
        }
    }
}
