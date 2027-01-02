package com.utecommerce.m3;

import com.sun.net.httpserver.HttpServer;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.service.impl.payment.MomoPaymentGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Dùng server giả thay MoMo để kiểm tra thông báo lỗi và việc bỏ khoảng trắng thừa trong khóa. */
class MomoGatewayErrorTest {

    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private HttpServer server;
    private int status = 200;
    private String response = "{\"resultCode\":0,\"payUrl\":\"https://momo.test/pay\"}";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private MomoPaymentGateway gateway(String accessKey, String secretKey) {
        return new MomoPaymentGateway("MOMO", accessKey, secretKey,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/",
                "http://localhost/return", "http://localhost/ipn");
    }

    private String pay(MomoPaymentGateway gateway) {
        return gateway.createPaymentUrl("REF1", new BigDecimal("100000.00"), "127.0.0.1", "Don hang");
    }

    @Test
    @DisplayName("Khóa dính khoảng trắng hoặc xuống dòng vẫn ký giống khóa sạch")
    void keysAreTrimmed() {
        assertThat(pay(gateway("access", "secret"))).isEqualTo("https://momo.test/pay");
        String clean = lastBody.get();
        pay(gateway(" access\n", "secret \n"));
        assertThat(lastBody.get()).isEqualTo(clean);
    }

    @Test
    @DisplayName("MoMo từ chối vì sai khóa thì không báo nhầm là mất kết nối")
    void rejectionIsNotReportedAsConnectionError() {
        status = 400;
        response = "{\"resultCode\":11007,\"message\":\"Invalid signature\"}";
        assertThatThrownBy(() -> pay(gateway("access", "wrong")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("MoMo từ chối");
    }

    @Test
    @DisplayName("Không gọi được MoMo thì báo lỗi kết nối")
    void connectionErrorIsReported() {
        MomoPaymentGateway gateway = gateway("access", "secret");
        server.stop(0);
        assertThatThrownBy(() -> pay(gateway))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Không kết nối được MoMo");
    }
}
