package com.utecommerce.service.impl.payment;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

final class HmacSigner {

    private HmacSigner() {
    }

    static String sign(String algorithm, String secret, String data) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), algorithm));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể tạo chữ ký " + algorithm, ex);
        }
    }

    /** So sánh hằng thời gian để không lộ chữ ký qua thời gian phản hồi. */
    static boolean matches(String expected, String actual) {
        return actual != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    /** Giá trị mẫu "your_..." trong application.yml được coi là chưa cấu hình. */
    static boolean isRealValue(String value) {
        return value != null && !value.isBlank() && !value.startsWith("your_");
    }
}
