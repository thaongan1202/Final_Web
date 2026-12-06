package com.utecommerce.service;

import com.utecommerce.entity.OtpType;

public interface EmailService {

    void sendOtpEmail(String toEmail, String fullName, String otpCode, OtpType otpType);
}
