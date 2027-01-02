package com.utecommerce.service.impl;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.utecommerce.dto.chat.AiChatMessage;
import com.utecommerce.service.AiChatClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

/** Gọi Claude API bằng SDK chính thức. Có giới hạn lượt mỗi ngày để khách vãng lai không làm phát sinh chi phí lớn. */
@Component
@Slf4j
public class ClaudeChatClient implements AiChatClient {

    private static final long MAX_TOKENS = 4096;
    /** Mỗi lượt giữ một kết nối DB của request (open-in-view), nên không cho chiếm hết pool. */
    private final Semaphore concurrentCalls = new Semaphore(4);

    private final String apiKey;
    private final String model;
    private final int dailyLimit;

    private AnthropicClient client;
    private LocalDate countedDay;
    private int callsToday;

    public ClaudeChatClient(@Value("${utecommerce.ai-chat.api-key:}") String apiKey,
                            @Value("${utecommerce.ai-chat.model:claude-opus-5-6}") String model,
                            @Value("${utecommerce.ai-chat.daily-limit:200}") int dailyLimit) {
        this.apiKey = apiKey.trim();
        this.model = model.trim();
        this.dailyLimit = dailyLimit;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public Optional<String> complete(String systemPrompt, List<AiChatMessage> history, String userMessage) {
        if (!isConfigured() || !concurrentCalls.tryAcquire()) {
            return Optional.empty();
        }
        try {
            if (!takeDailySlot()) {
                log.warn("Chatbox AI đã dùng hết {} lượt Claude hôm nay, chuyển sang câu trả lời nội bộ.", dailyLimit);
                return Optional.empty();
            }
            MessageCreateParams.Builder params = MessageCreateParams.builder()
                    .model(model)
                    .maxTokens(MAX_TOKENS)
                    .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                    .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                    .fallbacksDefault()
                    .system(systemPrompt);
            for (AiChatMessage turn : history) {
                if (turn.fromUser()) {
                    params.addUserMessage(turn.content());
                } else {
                    params.addAssistantMessage(turn.content());
                }
            }
            BetaMessage response = client().beta().messages().create(params.addUserMessage(userMessage).build());
            if (response.stopReason().filter(BetaStopReason.END_TURN::equals).isEmpty()) {
                log.warn("Claude dừng với lý do {}", response.stopReason().map(Object::toString).orElse("?"));
                return Optional.empty();
            }
            String text = response.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(block -> block.text())
                    .collect(Collectors.joining("\n")).trim();
            return text.isEmpty() ? Optional.empty() : Optional.of(text);
        } catch (RateLimitException ex) {
            log.warn("Claude API đang giới hạn lượt gọi (429).");
        } catch (AnthropicServiceException ex) {
            log.warn("Claude API trả lỗi HTTP {}: {}", ex.statusCode(), ex.getMessage());
        } catch (AnthropicException ex) {
            log.warn("Không gọi được Claude API: {}", ex.getMessage());
        } finally {
            concurrentCalls.release();
        }
        return Optional.empty();
    }

    private synchronized boolean takeDailySlot() {
        LocalDate today = LocalDate.now();
        if (!today.equals(countedDay)) {
            countedDay = today;
            callsToday = 0;
        }
        if (callsToday >= dailyLimit) {
            return false;
        }
        callsToday++;
        return true;
    }

    /** Tạo khi cần để bản deploy không có khóa không tốn thêm bộ nhớ. */
    private synchronized AnthropicClient client() {
        if (client == null) {
            client = AnthropicOkHttpClient.builder()
                    .apiKey(apiKey).timeout(Duration.ofSeconds(25)).maxRetries(1).build();
        }
        return client;
    }
}
