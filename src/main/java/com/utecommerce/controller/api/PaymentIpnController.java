package com.utecommerce.controller.api;

import com.utecommerce.dto.payment.PaymentResult;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Nhận thông báo kết quả thanh toán server-to-server từ VNPAY và MoMo. */
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentIpnController {

    private final PaymentService paymentService;

    /** VNPAY dựa vào RspCode để quyết định có gọi lại hay không: 00 và 02 là kết thúc. */
    @GetMapping("/vnpay-ipn")
    public Map<String, String> vnpayIpn(@RequestParam Map<String, String> params) {
        try {
            return switch (paymentService.handleCallback(PaymentMethod.VNPAY, params).code()) {
                case PAID, FAILED, PROCESSING -> vnpayResponse("00", "Confirm Success");
                case ALREADY_PAID, ALREADY_FAILED -> vnpayResponse("02", "Order already confirmed");
                case NOT_FOUND -> vnpayResponse("01", "Order not found");
                case INVALID_AMOUNT -> vnpayResponse("04", "Invalid amount");
                case INVALID_SIGNATURE -> vnpayResponse("97", "Invalid signature");
            };
        } catch (RuntimeException ex) {
            log.error("VNPAY IPN processing failed", ex);
            return vnpayResponse("99", "Unknown error");
        }
    }

    @PostMapping("/momo-ipn")
    public ResponseEntity<Void> momoIpn(@RequestBody Map<String, Object> body) {
        Map<String, String> params = new LinkedHashMap<>();
        body.forEach((key, value) -> params.put(key, value == null ? "" : value.toString()));
        PaymentResult result = paymentService.handleCallback(PaymentMethod.MOMO, params);
        return result.code() == PaymentResult.Code.INVALID_SIGNATURE
                ? ResponseEntity.badRequest().build()
                : ResponseEntity.noContent().build();
    }

    private static Map<String, String> vnpayResponse(String code, String message) {
        return Map.of("RspCode", code, "Message", message);
    }
}
