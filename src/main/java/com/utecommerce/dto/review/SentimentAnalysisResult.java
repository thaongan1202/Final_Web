package com.utecommerce.dto.review;

import com.utecommerce.entity.SentimentLabel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SentimentAnalysisResult {
    private SentimentLabel label;
    private double confidence;
    private double positiveScore;
    private double negativeScore;
    private double neutralScore;
    private double mixedScore;
    private List<String> keyPhrases;
    private boolean needsReview;
    private List<String> reviewReasons;
    /** CLOUD_API (AWS Serverless API Gateway) or LOCAL_FALLBACK (in-process bilingual NLP). */
    private String source;
    /** UUID persisted in AWS DynamoDB when analyzed via Cloud API. */
    private String cloudReviewId;
}
