package com.utecommerce.service;

import com.utecommerce.dto.review.SentimentAnalysisResult;

public interface SentimentAnalysisService {

    /**
     * Analyze a customer review comment using the configured AWS Cloud Sentiment Analysis API
     * (Final_Cloud_Sentiment_Analysis: POST /reviews), falling back gracefully to local bilingual
     * NLP when the Cloud API is disabled, unconfigured, unreachable, or returns non-English text.
     */
    SentimentAnalysisResult analyze(String comment, Integer rating, Long productId, String productName);

    /**
     * Run local bilingual sentiment analysis (mirrors Cloud VADER+YAKE rules + Vietnamese lexicon).
     */
    SentimentAnalysisResult analyzeLocally(String comment, Integer rating);

    /**
     * Returns true when AWS Cloud API integration is enabled and endpoint + auth token are set.
     */
    boolean isCloudConfigured();
}
