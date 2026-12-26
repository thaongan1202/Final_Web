package com.utecommerce.dto.review;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SentimentSummaryDTO {
    private long totalAnalyzed;
    private long pendingAnalysis;
    private long positiveCount;
    private long negativeCount;
    private long neutralCount;
    private long mixedCount;
    private long needsReviewCount;
    private long cloudApiCount;
    private double satisfactionRate;
    private double negativeRate;
    private double attentionRate;
    private boolean cloudConfigured;
}
