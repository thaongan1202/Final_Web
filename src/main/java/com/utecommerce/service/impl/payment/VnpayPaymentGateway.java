package com.utecommerce.service.impl.payment;

import com.utecommerce.dto.payment.PaymentCallback;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.service.PaymentGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** VNPAY PAY 2.1.0. Tài liệu: https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html */
@Component
public class VnpayPaymentGateway implements PaymentGateway {

    private static final String ALGORITHM = "HmacSHA512";
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int EXPIRE_MINUTES = 15;

    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final String returnUrl;
    private final Clock clock;

    public VnpayPaymentGateway(
            @Value("${payment.vnpay.tmn-code:}") String tmnCode,
            @Value("${payment.vnpay.hash-secret:}") String hashSecret,
            @Value("${payment.vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String payUrl,
            @Value("${payment.vnpay.return-url:http://localhost:8080/payment/vnpay-return}") String returnUrl,
            Clock clock) {
        this.tmnCode = tmnCode.strip();
        this.hashSecret = hashSecret.strip();
        this.payUrl = payUrl;
        this.returnUrl = returnUrl;
        this.clock = clock;
    }

    @Override
    public boolean supports(PaymentMethod method) {
        return method == PaymentMethod.VNPAY;
    }

    @Override
    public boolean isConfigured() {
        return HmacSigner.isRealValue(tmnCode) && HmacSigner.isRealValue(hashSecret);
    }

    @Override
    public String createPaymentUrl(String transactionRef, BigDecimal totalAmount, String clientIp, String orderInfo) {
        LocalDateTime now = LocalDateTime.now(clock.withZone(VIETNAM));
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", totalAmount.movePointRight(2).toBigIntegerExact().toString());
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", transactionRef);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", clientIp);
        params.put("vnp_CreateDate", now.format(DATE_FORMAT));
        params.put("vnp_ExpireDate", now.plusMinutes(EXPIRE_MINUTES).format(DATE_FORMAT));

        String query = toQuery(params);
        return payUrl + "?" + query + "&vnp_SecureHash=" + HmacSigner.sign(ALGORITHM, hashSecret, query);
    }

    @Override
    public boolean verifyCallbackSignature(Map<String, String> callbackParams) {
        if (!isConfigured()) {
            return false;
        }
        Map<String, String> signed = new TreeMap<>();
        callbackParams.forEach((key, value) -> {
            if (key.startsWith("vnp_") && value != null && !value.isEmpty()
                    && !key.equals("vnp_SecureHash") && !key.equals("vnp_SecureHashType")) {
                signed.put(key, value);
            }
        });
        return HmacSigner.matches(HmacSigner.sign(ALGORITHM, hashSecret, toQuery(signed)),
                callbackParams.get("vnp_SecureHash"));
    }

    @Override
    public PaymentCallback parseCallback(Map<String, String> params) {
        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.getOrDefault("vnp_TransactionStatus", "00"));
        return new PaymentCallback(
                params.get("vnp_TxnRef"),
                new BigDecimal(params.getOrDefault("vnp_Amount", "0")).movePointLeft(2),
                success ? PaymentCallback.Outcome.SUCCESS : PaymentCallback.Outcome.FAILED,
                params.get("vnp_TransactionNo"));
    }

    private static String toQuery(Map<String, String> sortedParams) {
        return sortedParams.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
