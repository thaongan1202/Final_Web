package com.utecommerce.controller;

import com.utecommerce.dto.auth.RegisterRequest;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserService userService;
    private final AccountIdentityService accountIdentityService;

    @GetMapping("/login")
    public String login(
            @RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "unverified", required = false) String unverified,
            @RequestParam(value = "locked", required = false) String locked,
            @RequestParam(value = "email", required = false) String email,
            @RequestParam(value = "logout", required = false) String logout,
            Model model
    ) {
        if (unverified != null) {
            model.addAttribute("unverifiedEmail", email != null ? email.trim() : "");
            model.addAttribute("errorMessage",
                    "Tài khoản chưa kích hoạt OTP qua Email! Vui lòng xác thực OTP hoặc đăng ký lại.");
        } else if (locked != null) {
            model.addAttribute("errorMessage", "Tài khoản của bạn hiện đang bị tạm khóa.");
        } else if (error != null) {
            model.addAttribute("errorMessage", "Username/Gmail hoặc mật khẩu không chính xác!");
        }
        if (logout != null) {
            model.addAttribute("successMessage", "Đã đăng xuất thành công!");
        }
        model.addAttribute("pageTitle", "Đăng nhập - UTECommerce");
        return "client/login";
    }

    @GetMapping("/register")
    public String register(Model model) {
        model.addAttribute("pageTitle", "Đăng ký tài khoản - UTECommerce");
        model.addAttribute("registerRequest", new RegisterRequest());
        return "client/register";
    }

    @PostMapping("/register")
    public String handleRegister(
            @Valid @ModelAttribute("registerRequest") RegisterRequest request,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            String firstError = bindingResult.getAllErrors().isEmpty()
                    ? "Thông tin đăng ký chưa hợp lệ, vui lòng kiểm tra lại."
                    : bindingResult.getAllErrors().get(0).getDefaultMessage();
            model.addAttribute("errorMessage", firstError);
            model.addAttribute("pageTitle", "Đăng ký tài khoản - UTECommerce");
            return "client/register";
        }

        try {
            var registered = userService.register(request);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đăng ký thành công! Mã OTP kích hoạt đã được gửi đến email " + registered.getEmail() + ".");
            return "redirect:/verify-otp?email=" + java.net.URLEncoder.encode(
                    registered.getEmail(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("pageTitle", "Đăng ký tài khoản - UTECommerce");
            return "client/register";
        } catch (Exception e) {
            log.error("Lỗi khi đăng ký tài khoản", e);
            model.addAttribute("errorMessage", "Đã xảy ra lỗi, vui lòng thử lại sau!");
            model.addAttribute("pageTitle", "Đăng ký tài khoản - UTECommerce");
            return "client/register";
        }
    }

    @GetMapping("/verify-otp")
    public String verifyOtpPage(@RequestParam(required = false) String email, Model model) {
        model.addAttribute("email", email != null ? email.trim() : "");
        model.addAttribute("pageTitle", "Xác thực OTP kích hoạt tài khoản - UTECommerce");
        return "client/verify-otp";
    }

    @PostMapping("/verify-otp")
    public String handleVerifyOtp(
            @RequestParam String email,
            @RequestParam String otp,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (accountIdentityService.verifyRegistrationOtp(email, otp)) {
            redirectAttributes.addFlashAttribute("successMessage",
                    "Kích hoạt tài khoản thành công! Bạn có thể đăng nhập ngay bây giờ.");
            return "redirect:/login";
        }
        model.addAttribute("email", email != null ? email.trim() : "");
        model.addAttribute("errorMessage", "Mã OTP không đúng, đã hết hạn hoặc vượt quá số lần thử.");
        model.addAttribute("pageTitle", "Xác thực OTP kích hoạt tài khoản - UTECommerce");
        return "client/verify-otp";
    }

    @PostMapping("/verify-otp/resend")
    public String resendOtp(@RequestParam String email, RedirectAttributes redirectAttributes) {
        try {
            accountIdentityService.resendRegistrationOtp(email);
            redirectAttributes.addFlashAttribute("successMessage", "Đã gửi lại mã OTP mới đến email " + email.trim() + ".");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/verify-otp?email=" + java.net.URLEncoder.encode(
                email != null ? email.trim() : "", java.nio.charset.StandardCharsets.UTF_8);
    }

    @GetMapping("/forgot-password")
    public String forgotPassword(Model model) {
        model.addAttribute("pageTitle", "Quên mật khẩu - UTECommerce");
        return "client/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String requestPasswordReset(@RequestParam String email, Model model) {
        model.addAttribute("pageTitle", "Quên mật khẩu - UTECommerce");
        model.addAttribute("email", email.trim());
        try {
            accountIdentityService.requestPasswordReset(email);
            model.addAttribute("otpSent", true);
            model.addAttribute("successMessage", "Nếu Gmail thuộc tài khoản UTECommerce, mã OTP sẽ được gửi đến hộp thư đó.");
        } catch (Exception e) {
            model.addAttribute("errorMessage", e.getMessage());
        }
        return "client/forgot-password";
    }

    @PostMapping("/forgot-password/reset")
    public String resetPassword(
            @RequestParam String email,
            @RequestParam String otp,
            @RequestParam String newPassword,
            @RequestParam String confirmPassword,
            Model model) {
        model.addAttribute("pageTitle", "Quên mật khẩu - UTECommerce");
        model.addAttribute("email", email.trim());
        model.addAttribute("otpSent", true);
        if (!isStrongPassword(newPassword)) {
            model.addAttribute("errorMessage", "Mật khẩu mới phải từ 8 đến 20 ký tự, gồm cả chữ cái và chữ số (không chứa khoảng trắng).");
        } else if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("errorMessage", "Mật khẩu xác nhận không khớp.");
        } else if (accountIdentityService.resetPassword(email, otp, newPassword)) {
            model.addAttribute("otpSent", false);
            model.addAttribute("successMessage", "Đổi mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.");
        } else {
            model.addAttribute("errorMessage", "OTP không đúng, đã hết hạn hoặc đã vượt quá số lần thử.");
        }
        return "client/forgot-password";
    }

    private boolean isStrongPassword(String password) {
        return password != null
                && password.matches("^(?=.*[A-Za-z])(?=.*[0-9])[A-Za-z0-9!\"#$%&'()*+,\\-./:;<=>?@\\[\\]^_`{|}~]{8,20}$");
    }
}
