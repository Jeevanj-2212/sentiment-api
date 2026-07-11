package com.sentiment.sentiment_api.dto;

import java.io.Serializable;
import java.util.List;

public record SentimentAnalysisResult(
        String overallSentiment,
        Integer confidenceScore,
        List<String> keyDrivers,
        List<String> riskFactors

) implements Serializable { }

