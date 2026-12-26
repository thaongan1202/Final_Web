package com.utecommerce.service.impl;

import com.utecommerce.dto.review.SentimentAnalysisResult;
import com.utecommerce.entity.SentimentLabel;
import com.utecommerce.service.SentimentAnalysisService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class SentimentAnalysisServiceImpl implements SentimentAnalysisService {

    public static final String SOURCE_CLOUD_API = "CLOUD_API";
    public static final String SOURCE_LOCAL_FALLBACK = "LOCAL_FALLBACK";

    private static final int CLOUD_MAX_CHARS = 1000;
    private static final Pattern HTML_TAG_RE = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE_RE = Pattern.compile("\\s+");
    private static final Pattern NON_WORD_RE = Pattern.compile("[^\\p{L}\\p{N}\\s]+");
    private static final Pattern CONTRAST_RE = Pattern.compile(
            "\\b(?:but|however|although|yet|except|unfortunately|until|whereas|nhưng|tuy nhiên|mặc dù|song|tiếc là|dù)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern IRONY_RE = Pattern.compile(
            "^yeah[ ,]+right\\b|(?:/s|🙄)\\s*[.!?]*$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EXCLAMATION_RE = Pattern.compile(
            "^(?:oh|wow|ôi|trời)[ ,!]+(?:great|brilliant|perfect|fantastic|wonderful|tuyệt|tốt quá|đỉnh quá)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern FAILURE_RE = Pattern.compile(
            "\\b(?:defective|died|dead|broken|broke|failed|ruined|cracked|leaked|leaks|leaking|lỗi|hư|hỏng|rách|bẩn|sai màu|sai size|phí tiền)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final List<String> POSITIVE_PHRASES = List.of(
            "rất hài lòng", "rất thích", "rất đẹp", "rất tốt", "rất êm", "rất mềm",
            "đáng tiền", "chất lượng tốt", "chất lượng cao", "chất vải đẹp", "vải đẹp",
            "vải mềm", "thoáng mát", "chuẩn form", "form chuẩn", "form đẹp", "lên form đẹp",
            "giao hàng nhanh", "giao nhanh", "đóng gói cẩn thận", "đóng gói kỹ",
            "đường may đẹp", "đường may tỉ mỉ", "đường may chắc chắn", "mặc rất thoải mái",
            "mặc thoải mái", "đúng mô tả", "đúng như hình", "đúng hình", "ưng ý", "tuyệt vời",
            "xuất sắc", "hoàn hảo", "sẽ ủng hộ", "mua lại", "highly recommend", "great quality",
            "super fast", "well made", "true to size", "worth the money", "fast shipping",
            "very comfortable", "love it", "excellent", "fantastic", "wonderful", "perfect",
            "durable", "sturdy", "reliable", "affordable", "comfortable", "awesome", "amazing",
            "good", "great", "nice", "love", "happy", "satisfied", "recommend", "best", "soft",
            "đẹp", "tốt", "ổn áp", "xịn", "mềm", "mát", "vừa vặn", "chắc chắn", "nhanh",
            "nhiệt tình", "chu đáo", "thích", "hài lòng", "ok", "oke", "tuyệt"
    );

    private static final List<String> NEGATIVE_PHRASES = List.of(
            "stopped working", "stop working", "didn't work", "doesn't work", "don't work",
            "dead on arrival", "fell apart", "broke down", "waste of money", "waste of time",
            "not as advertised", "not as described", "too small", "too large", "too tight",
            "too loose", "poor quality", "bad quality", "bad experience", "never again",
            "rất tệ", "quá tệ", "quá thất vọng", "thất vọng", "phí tiền", "tốn tiền",
            "không đáng tiền", "không giống hình", "khác xa hình", "không đúng mô tả",
            "giao hàng chậm", "giao chậm", "giao trễ", "đóng gói sơ sài", "đóng gói ẩu",
            "đường chỉ lỗi", "chỉ thừa nhiều", "bung chỉ", "sút chỉ", "bị rách", "bị lỗi",
            "bị bẩn", "bị hư", "bị hỏng", "bị phai màu", "ra màu", "phai màu", "nhăn nhúm",
            "vải mỏng", "vải nóng", "vải cứng", "chất vải xấu", "mặc bị ngứa", "hàng giả",
            "kém chất lượng", "chất lượng kém", "sai màu", "sai size", "thiếu hàng",
            "defective", "malfunctioning", "malfunction", "cracked", "flimsy", "unusable",
            "overheats", "broken", "broke", "damaged", "horrible", "terrible", "awful",
            "disappointed", "disappointing", "worst", "bad", "poor", "ugly", "cheap", "scam",
            "fake", "noisy", "refund", "return", "hate", "drawback", "leaking", "leak",
            "rách", "hỏng", "hư", "lỗi", "xấu", "tệ", "chậm", "bẩn", "dơ", "chật", "rộng",
            "mỏng", "nhăn", "ngứa", "thô", "đắt", "dở", "chán", "bực", "trả hàng"
    );

    private static final Set<String> NEGATION_WORDS = Set.of(
            "not", "no", "never", "hardly", "barely", "without", "didn't", "doesn't",
            "don't", "won't", "can't", "couldn't", "wouldn't", "isn't", "aren't", "wasn't",
            "không", "chưa", "chẳng", "đừng", "chớ", "ko", "k"
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "that", "this", "with", "have", "has", "was", "were", "are",
            "but", "not", "you", "your", "from", "they", "them", "very", "just", "will", "had",
            "product", "item", "thing", "stuff", "order", "purchase", "review", "shop", "store",
            "mình", "tôi", "bạn", "của", "cho", "với", "những", "được", "này", "rất", "quá",
            "lắm", "luôn", "cũng", "nhưng", "tuy", "nhiên", "mặc", "khi", "thấy", "mua", "nhận",
            "nhé", "nha", "ạ", "ơi", "là", "có", "và", "đã", "đang", "sẽ", "một", "các", "cái",
            "chiếc", "về", "như", "thì", "mà", "để", "nên", "vì", "do", "từ", "lại", "rồi", "hơn",
            "nhất", "khiến", "vẫn", "đều", "trong", "ngoài", "trên", "dưới", "hàng", "sản", "phẩm"
    );

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final boolean cloudEnabled;
    private final String apiBaseUrl;
    private final String authToken;
    private final int timeoutMs;
    private final double confidenceThreshold;
    private final boolean sendVietnameseToCloud;

    public SentimentAnalysisServiceImpl(
            ObjectMapper objectMapper,
            @Value("${utecommerce.sentiment.cloud.enabled:false}") boolean cloudEnabled,
            @Value("${utecommerce.sentiment.cloud.api-base-url:}") String apiBaseUrl,
            @Value("${utecommerce.sentiment.cloud.auth-token:}") String authToken,
            @Value("${utecommerce.sentiment.cloud.timeout-ms:5000}") int timeoutMs,
            @Value("${utecommerce.sentiment.cloud.confidence-threshold:0.55}") double confidenceThreshold,
            @Value("${utecommerce.sentiment.cloud.send-vietnamese:false}") boolean sendVietnameseToCloud) {
        this.objectMapper = objectMapper;
        this.cloudEnabled = cloudEnabled;
        this.apiBaseUrl = apiBaseUrl == null ? "" : apiBaseUrl.trim().replaceAll("/+$", "");
        this.authToken = authToken == null ? "" : authToken.trim();
        this.timeoutMs = Math.max(1000, timeoutMs);
        this.confidenceThreshold = confidenceThreshold;
        this.sendVietnameseToCloud = sendVietnameseToCloud;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(this.timeoutMs))
                .build();
    }

    @Override
    public boolean isCloudConfigured() {
        return cloudEnabled && !apiBaseUrl.isBlank() && !authToken.isBlank()
                && !apiBaseUrl.contains("your-api-id") && !authToken.contains("your_cognito");
    }

    @Override
    public SentimentAnalysisResult analyze(String comment, Integer rating, Long productId, String productName) {
        String normalized = normalizeText(comment);
        if (normalized.isEmpty()) {
            return SentimentAnalysisResult.builder()
                    .label(SentimentLabel.NEUTRAL)
                    .confidence(1.0)
                    .positiveScore(0.0)
                    .negativeScore(0.0)
                    .neutralScore(1.0)
                    .mixedScore(0.0)
                    .keyPhrases(List.of())
                    .needsReview(true)
                    .reviewReasons(List.of("VERY_SHORT_TEXT"))
                    .source(SOURCE_LOCAL_FALLBACK)
                    .build();
        }

        if (isCloudConfigured()) {
            boolean likelyNonEnglish = nonLatinLetterRatio(normalized) > 0.25;
            if (!likelyNonEnglish || sendVietnameseToCloud) {
                try {
                    return callCloudApi(normalized, rating, productId, productName);
                } catch (Exception ex) {
                    log.warn("Cloud Sentiment API call failed (url={}), falling back to local NLP: {}",
                            apiBaseUrl, ex.getMessage());
                }
            } else {
                log.debug("Skipping English-only Cloud Sentiment API for Vietnamese review; using local bilingual NLP.");
            }
        }

        return analyzeLocally(normalized, rating);
    }

    private SentimentAnalysisResult callCloudApi(
            String normalizedText, Integer rating, Long productId, String productName) throws Exception {
        String payloadText = normalizedText.length() > CLOUD_MAX_CHARS
                ? normalizedText.substring(0, CLOUD_MAX_CHARS)
                : normalizedText;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", payloadText);
        if (rating != null && rating >= 1 && rating <= 5) {
            body.put("rating", rating);
        }
        if (productId != null) {
            body.put("productId", String.valueOf(productId));
        }
        if (productName != null && !productName.isBlank()) {
            body.put("productName", productName.length() > 200 ? productName.substring(0, 200) : productName);
        }
        body.put("reviewDate", LocalDate.now().toString());

        String jsonBody = objectMapper.writeValueAsString(body);
        String authHeader = authToken.toLowerCase(Locale.ROOT).startsWith("bearer ")
                ? authToken
                : "Bearer " + authToken;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + "/reviews"))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .header("Authorization", authHeader)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200 && response.statusCode() != 201) {
            throw new IllegalStateException("HTTP " + response.statusCode() + " from Cloud Sentiment API");
        }

        JsonNode root = objectMapper.readTree(response.body());
        SentimentLabel label = SentimentLabel.fromString(root.path("sentiment").asText("NEUTRAL"));
        JsonNode scores = root.path("scores");
        double pos = round4(scores.path("positive").asDouble(0.0));
        double neg = round4(scores.path("negative").asDouble(0.0));
        double neu = round4(scores.path("neutral").asDouble(0.0));
        double mix = round4(scores.path("mixed").asDouble(0.0));
        double confidence = round4(dominantScore(label, pos, neg, neu, mix));

        List<String> keyPhrases = new ArrayList<>();
        JsonNode kpNode = root.path("keyPhrases");
        if (kpNode.isArray()) {
            for (JsonNode item : kpNode) {
                String phrase = item.path("text").asText("").trim();
                if (!phrase.isEmpty()) {
                    keyPhrases.add(phrase);
                }
                if (keyPhrases.size() >= 6) {
                    break;
                }
            }
        }

        List<String> reasons = new ArrayList<>();
        JsonNode reasonsNode = root.path("reviewReasons");
        if (reasonsNode.isArray()) {
            for (JsonNode r : reasonsNode) {
                String code = r.asText("").trim();
                if (!code.isEmpty()) {
                    reasons.add(code);
                }
            }
        }

        String cloudReviewId = root.path("reviewId").asText(null);
        boolean needsReview = root.path("needsReview").asBoolean(!reasons.isEmpty());

        log.info("Analyzed review via AWS Cloud Sentiment API: reviewId={}, label={}, confidence={}, needsReview={}",
                cloudReviewId, label, confidence, needsReview);

        return SentimentAnalysisResult.builder()
                .label(label)
                .confidence(confidence)
                .positiveScore(pos)
                .negativeScore(neg)
                .neutralScore(neu)
                .mixedScore(mix)
                .keyPhrases(keyPhrases)
                .needsReview(needsReview)
                .reviewReasons(reasons)
                .source(SOURCE_CLOUD_API)
                .cloudReviewId(cloudReviewId)
                .build();
    }

    @Override
    public SentimentAnalysisResult analyzeLocally(String comment, Integer rating) {
        String normalized = normalizeText(comment);
        String lower = normalized.toLowerCase(Locale.ROOT).replace('’', '\'');
        boolean suspectedIrony = isSuspectedIrony(lower);

        String[] clauses = CONTRAST_RE.split(lower, 6);
        double posHits = 0.0;
        double negHits = 0.0;
        boolean hasPositiveClause = false;
        boolean hasNegativeClause = false;

        for (String rawClause : clauses) {
            String clause = rawClause.trim();
            if (clause.isEmpty()) {
                continue;
            }
            double[] clauseScores = scoreClause(clause);
            posHits += clauseScores[0];
            negHits += clauseScores[1];
            if (clauseScores[0] >= 1.0 && clauseScores[0] > clauseScores[1]) {
                hasPositiveClause = true;
            }
            if (clauseScores[1] >= 1.0 && clauseScores[1] > clauseScores[0]) {
                hasNegativeClause = true;
            }
        }

        if (suspectedIrony && posHits > 0) {
            negHits += posHits + 1.5;
            posHits = 0.0;
            hasPositiveClause = false;
            hasNegativeClause = true;
        }

        // Convert raw lexical hits into VADER-like 4-way distribution
        double posRaw = posHits == 0.0 ? 0.0 : posHits / (posHits + 1.6);
        double negRaw = negHits == 0.0 ? 0.0 : negHits / (negHits + 1.6);
        double neuRaw = Math.max(0.08, 1.0 - Math.min(0.92, (posRaw + negRaw) * 0.72));

        boolean isMixed = !suspectedIrony && ((hasPositiveClause && hasNegativeClause)
                || (posRaw >= 0.25 && negRaw >= 0.25 && Math.min(posRaw, negRaw) / Math.max(posRaw, negRaw) >= 0.45));

        SentimentLabel label;
        double mixedRaw;
        if (isMixed) {
            label = SentimentLabel.MIXED;
            mixedRaw = Math.min(1.0, 2.0 * Math.min(posRaw, negRaw) + 0.25);
        } else if (posRaw - negRaw >= 0.12) {
            label = SentimentLabel.POSITIVE;
            mixedRaw = Math.min(posRaw, negRaw) * 0.35;
        } else if (negRaw - posRaw >= 0.12) {
            label = SentimentLabel.NEGATIVE;
            mixedRaw = Math.min(posRaw, negRaw) * 0.35;
        } else {
            label = SentimentLabel.NEUTRAL;
            mixedRaw = Math.min(posRaw, negRaw) * 0.35;
        }

        double total = posRaw + negRaw + neuRaw + mixedRaw;
        if (total <= 0.0) {
            total = 1.0;
        }
        double posScore = round4(posRaw / total);
        double negScore = round4(negRaw / total);
        double neuScore = round4(neuRaw / total);
        double mixScore = round4(mixedRaw / total);
        double confidence = round4(dominantScore(label, posScore, negScore, neuScore, mixScore));

        List<String> keyPhrases = extractLocalKeyPhrases(lower);
        List<String> reasons = computeNeedsReviewReasons(normalized, label, confidence, suspectedIrony, rating);

        return SentimentAnalysisResult.builder()
                .label(label)
                .confidence(confidence)
                .positiveScore(posScore)
                .negativeScore(negScore)
                .neutralScore(neuScore)
                .mixedScore(mixScore)
                .keyPhrases(keyPhrases)
                .needsReview(!reasons.isEmpty())
                .reviewReasons(reasons)
                .source(SOURCE_LOCAL_FALLBACK)
                .build();
    }

    private double[] scoreClause(String clause) {
        double pos = 0.0;
        double neg = 0.0;
        String working = " " + clause + " ";

        for (String phrase : NEGATIVE_PHRASES) {
            int idx = working.indexOf(phrase);
            if (idx >= 0 && isBoundaryMatch(working, idx, phrase.length())) {
                double weight = phrase.contains(" ") ? 1.5 : 1.0;
                if (isNegatedBefore(working, idx)) {
                    pos += weight * 0.6;
                } else {
                    neg += weight;
                }
                working = maskMatched(working, idx, phrase.length());
            }
        }

        for (String phrase : POSITIVE_PHRASES) {
            int idx = working.indexOf(phrase);
            if (idx >= 0 && isBoundaryMatch(working, idx, phrase.length())) {
                double weight = phrase.contains(" ") ? 1.5 : 1.0;
                if (isNegatedBefore(working, idx)) {
                    neg += weight * 1.1;
                } else {
                    pos += weight;
                }
                working = maskMatched(working, idx, phrase.length());
            }
        }

        return new double[]{pos, neg};
    }

    private boolean isBoundaryMatch(String text, int start, int length) {
        int end = start + length;
        boolean leftOk = start == 0 || !Character.isLetterOrDigit(text.charAt(start - 1));
        boolean rightOk = end >= text.length() || !Character.isLetterOrDigit(text.charAt(end));
        return leftOk && rightOk;
    }

    private boolean isNegatedBefore(String text, int start) {
        String prefix = text.substring(Math.max(0, start - 28), start).trim();
        if (prefix.isEmpty()) {
            return false;
        }
        String[] tokens = prefix.split("\\s+");
        int lookback = Math.min(3, tokens.length);
        for (int i = tokens.length - 1; i >= tokens.length - lookback; i--) {
            String token = tokens[i].replaceAll("^[^\\p{L}']+|[^\\p{L}']+$", "");
            if (NEGATION_WORDS.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private String maskMatched(String text, int start, int length) {
        char[] chars = text.toCharArray();
        Arrays.fill(chars, start, Math.min(chars.length, start + length), ' ');
        return new String(chars);
    }

    private boolean isSuspectedIrony(String lower) {
        if (IRONY_RE.matcher(lower).find()) {
            return true;
        }
        if (EXCLAMATION_RE.matcher(lower).find()) {
            Matcher fault = FAILURE_RE.matcher(lower);
            while (fault.find()) {
                if (!isNegatedBefore(lower, fault.start())) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<String> extractLocalKeyPhrases(String lower) {
        Set<String> phrases = new LinkedHashSet<>();

        for (String phrase : POSITIVE_PHRASES) {
            if (phrase.contains(" ") && lower.contains(phrase)) {
                phrases.add(phrase);
            }
        }
        for (String phrase : NEGATIVE_PHRASES) {
            if (phrase.contains(" ") && lower.contains(phrase)) {
                phrases.add(phrase);
            }
        }

        if (phrases.size() < 6) {
            String cleaned = NON_WORD_RE.matcher(lower).replaceAll(" ");
            String[] words = WHITESPACE_RE.split(cleaned.trim());
            Map<String, Integer> freq = new LinkedHashMap<>();
            for (String w : words) {
                if (w.length() < 3 || STOP_WORDS.contains(w) || w.chars().allMatch(Character::isDigit)) {
                    continue;
                }
                freq.merge(w, 1, Integer::sum);
            }
            freq.entrySet().stream()
                    .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed())
                    .map(Map.Entry::getKey)
                    .forEach(token -> {
                        if (phrases.size() < 6) {
                            phrases.add(token);
                        }
                    });
        }

        return phrases.stream().limit(6).toList();
    }

    private List<String> computeNeedsReviewReasons(
            String normalizedText,
            SentimentLabel label,
            double confidence,
            boolean suspectedIrony,
            Integer rating) {
        List<String> reasons = new ArrayList<>();
        if (suspectedIrony) {
            reasons.add("SUSPECTED_IRONY");
        }
        if (label == SentimentLabel.MIXED) {
            reasons.add("MIXED_SENTIMENT");
        }
        if (confidence < confidenceThreshold) {
            reasons.add("LOW_CONFIDENCE");
        }
        if (normalizedText.length() < 12) {
            reasons.add("VERY_SHORT_TEXT");
        }
        if (rating != null) {
            if (rating <= 2 && label == SentimentLabel.POSITIVE) {
                reasons.add("RATING_CONFLICT");
            } else if (rating >= 4 && label == SentimentLabel.NEGATIVE) {
                reasons.add("RATING_CONFLICT");
            }
        }
        return reasons;
    }

    private double dominantScore(SentimentLabel label, double pos, double neg, double neu, double mix) {
        return switch (label) {
            case POSITIVE -> pos;
            case NEGATIVE -> neg;
            case MIXED -> mix;
            case NEUTRAL -> neu;
        };
    }

    private double nonLatinLetterRatio(String text) {
        int letters = 0;
        int nonAscii = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isLetter(ch)) {
                letters++;
                if (ch > 127) {
                    nonAscii++;
                }
            }
        }
        return letters == 0 ? 0.0 : (double) nonAscii / letters;
    }

    private String normalizeText(String raw) {
        if (raw == null) {
            return "";
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC);
        text = HTML_TAG_RE.matcher(text).replaceAll(" ");
        return WHITESPACE_RE.matcher(text).replaceAll(" ").trim();
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
