package com.utecommerce.service.impl.payment;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.payment.PaymentCallback;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.service.PaymentGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * MoMo payWithMethod v2: khách tự chọn Ví MoMo, thẻ ATM hoặc thẻ quốc tế trên trang MoMo.
 * Nhờ có thẻ nên thử được trên môi trường test mà không cần app MoMo test.
 */
@Component
@Slf4j
public class MomoPaymentGateway implements PaymentGateway {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String REQUEST_TYPE = "payWithMethod";
    /** Các resultCode chưa phải kết quả cuối, phải chờ callback tiếp theo. */
    private static final Set<String> PROCESSING_CODES = Set.of("1000", "7000", "7002", "9000");
    private static final List<String> CREATE_SIGNED_FIELDS = List.of(
            "accessKey", "amount", "extraData", "ipnUrl", "orderId", "orderInfo",
            "partnerCode", "redirectUrl", "requestId", "requestType");
    private static final List<String> RESULT_SIGNED_FIELDS = List.of(
            "accessKey", "amount", "extraData", "message", "orderId", "orderInfo", "orderType",
            "partnerCode", "payType", "requestId", "responseTime", "resultCode", "transId");

    private final String partnerCode;
    private final String accessKey;
    private final String secretKey;
    private final String endpoint;
    private final String redirectUrl;
    private final String ipnUrl;
    private final RestClient restClient;

    public MomoPaymentGateway(
            @Value("${payment.momo.partner-code:}") String partnerCode,
            @Value("${payment.momo.access-key:}") String accessKey,
            @Value("${payment.momo.secret-key:}") String secretKey,
            @Value("${payment.momo.endpoint:https://test-payment.momo.vn/v2/gateway/api/create}") String endpoint,
            @Value("${payment.momo.redirect-url:http://localhost:8080/payment/momo-return}") String redirectUrl,
            @Value("${payment.momo.ipn-url:http://localhost:8080/api/v1/payments/momo-ipn}") String ipnUrl) {
        // Khóa dán vào Render dễ dính khoảng trắng hoặc xuống dòng, làm MoMo báo sai chữ ký
        this.partnerCode = partnerCode.strip();
        this.accessKey = accessKey.strip();
        this.secretKey = secretKey.strip();
        this.endpoint = endpoint;
        this.redirectUrl = redirectUrl;
        this.ipnUrl = ipnUrl;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public boolean supports(PaymentMethod method) {
        return method == PaymentMethod.MOMO;
    }

    @Override
    public boolean isConfigured() {
        return HmacSigner.isRealValue(partnerCode)
                && HmacSigner.isRealValue(accessKey)
                && HmacSigner.isRealValue(secretKey);
    }

    @Override
    public String createPaymentUrl(String transactionRef, BigDecimal totalAmount, String clientIp, String orderInfo) {
        Map<String, String> signed = new LinkedHashMap<>();
        signed.put("partnerCode", partnerCode);
        signed.put("requestId", transactionRef);
        signed.put("amount", totalAmount.toBigIntegerExact().toString());
        signed.put("orderId", transactionRef);
        signed.put("orderInfo", orderInfo);
        signed.put("redirectUrl", redirectUrl);
        signed.put("ipnUrl", ipnUrl);
        signed.put("requestType", REQUEST_TYPE);
        signed.put("extraData", "");

        Map<String, Object> body = new LinkedHashMap<>(signed);
        body.put("amount", totalAmount.toBigIntegerExact().longValueExact());
        body.put("lang", "vi");
        body.put("signature", sign(CREATE_SIGNED_FIELDS, signed));

        Map<String, Object> response;
        try {
            response = restClient.post().uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
        } catch (RestClientResponseException ex) {
            // MoMo trả lời nhưng từ chối (4xx/5xx), ví dụ 11007 là sai khóa; khác với lỗi mất kết nối bên dưới
            log.error("MoMo rejected ref={}: HTTP {} body={}", transactionRef,
                    ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw BusinessException.badRequest(
                    "MoMo từ chối tạo giao dịch, vui lòng thử lại hoặc chọn cách thanh toán khác.");
        } catch (RestClientException ex) {
            log.error("MoMo create payment failed for ref={}", transactionRef, ex);
            throw BusinessException.badRequest("Không kết nối được MoMo, vui lòng thử lại sau.");
        }
        Object payUrl = response == null ? null : response.get("payUrl");
        if (payUrl == null || !"0".equals(String.valueOf(response.get("resultCode")))) {
            log.warn("MoMo rejected ref={}: resultCode={} message={}", transactionRef,
                    response == null ? null : response.get("resultCode"),
                    response == null ? null : response.get("message"));
            throw BusinessException.badRequest("MoMo từ chối tạo giao dịch, vui lòng thử lại hoặc chọn cách thanh toán khác.");
        }
        return payUrl.toString();
    }

    @Override
    public boolean verifyCallbackSignature(Map<String, String> callbackParams) {
        return isConfigured()
                && HmacSigner.matches(sign(RESULT_SIGNED_FIELDS, callbackParams), callbackParams.get("signature"));
    }

    @Override
    public PaymentCallback parseCallback(Map<String, String> params) {
        String resultCode = params.get("resultCode");
        PaymentCallback.Outcome outcome;
        if ("0".equals(resultCode)) {
            outcome = PaymentCallback.Outcome.SUCCESS;
        } else if (PROCESSING_CODES.contains(String.valueOf(resultCode))) {
            outcome = PaymentCallback.Outcome.PROCESSING;
        } else {
            outcome = PaymentCallback.Outcome.FAILED;
        }
        return new PaymentCallback(params.get("orderId"),
                new BigDecimal(params.getOrDefault("amount", "0")), outcome, params.get("transId"));
    }

    /** accessKey luôn lấy từ cấu hình, không lấy từ dữ liệu gửi đến. */
    private String sign(List<String> fields, Map<String, String> values) {
        String raw = fields.stream()
                .map(f -> f + "=" + ("accessKey".equals(f) ? accessKey : values.getOrDefault(f, "")))
                .collect(Collectors.joining("&"));
        return HmacSigner.sign(ALGORITHM, secretKey, raw);
    }
}
