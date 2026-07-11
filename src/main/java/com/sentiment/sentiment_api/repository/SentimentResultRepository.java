package com.sentiment.sentiment_api.repository;

import com.sentiment.sentiment_api.dto.SentimentAnalysisResult;
import com.sentiment.sentiment_api.entity.SentimentResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SentimentResultRepository extends JpaRepository<SentimentResult, UUID> {
    Optional<SentimentResult> findByJob_JobId(UUID jobId);
}
