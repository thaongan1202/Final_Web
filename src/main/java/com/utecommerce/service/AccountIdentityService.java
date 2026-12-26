package com.utecommerce.service;

import com.utecommerce.entity.User;

public interface AccountIdentityService {
    void requestRegistrationOtp(User user);
    void resendRegistrationOtp(String email);
    boolean verifyRegistrationOtp(String email, String otp);
    void requestPasswordReset(String email);
    boolean resetPassword(String email, String otp, String newPassword);
    void requestEmailChange(User user, String newEmail);
    boolean confirmEmailChange(User user, String otp);
}
