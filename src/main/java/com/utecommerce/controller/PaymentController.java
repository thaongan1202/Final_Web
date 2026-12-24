package com.utecommerce.controller;

import com.utecommerce.dto.payment.PaymentResult;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Trang khách được cổng thanh toán chuyển về. Dữ liệu trả về có chữ ký giống IPN nên cũng được ghi nhận tại đây:
 * khi chạy localhost, VNPAY/MoMo không gọi được IPN. Xử lý trùng với IPN là an toàn vì handleCallback idempotent.
 */
@Controller
@RequestMapping("/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @GetMapping("/vnpay-return")
    public String vnpayReturn(@RequestParam Map<String, String> params, Model model) {
        return showResult(PaymentMethod.VNPAY, params, model);
    }

    @GetMapping("/momo-return")
    public String momoReturn(@RequestParam Map<String, String> params, Model model) {
        return showResult(PaymentMethod.MOMO, params, model);
    }

    private String showResult(PaymentMethod method, Map<String, String> params, Model model) {
        PaymentResult result = paymentService.handleCallback(method, params);
        model.addAttribute("result", result);
        model.addAttribute("method", method);
        model.addAttribute("pageTitle", "Kết quả thanh toán - UTECommerce");
        return "client/payment-result";
    }

    static String clientIp(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return ip == null || ip.contains(":") ? "127.0.0.1" : ip;
    }
}
