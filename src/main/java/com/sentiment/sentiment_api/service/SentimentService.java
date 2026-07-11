package com.sentiment.sentiment_api.service;

import com.fasterxml.jackson.core.JsonProcessingException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentiment.sentiment_api.Enum.JobStatus;
import com.sentiment.sentiment_api.dto.SentimentAnalysisResult;
import com.sentiment.sentiment_api.entity.SentimentJob;
import com.sentiment.sentiment_api.entity.SentimentResult;
import com.sentiment.sentiment_api.repository.SentimentJobRepository;
import com.sentiment.sentiment_api.repository.SentimentResultRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor // Automatically handles constructor injection for final fields
public class SentimentService {

    private final StringRedisTemplate redisTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final SentimentJobRepository jobRepository;

    private static final String KAFKA_TOPIC = "sentiment-tasks-v1";
    private final SentimentResultRepository resultRepository;
    private final ObjectMapper objectMapper;

    public Map<String, Object> processSentimentRequest(String ticker) {
        String redisKey = "Sentiment:" + ticker.toUpperCase();
        String cachedData = redisTemplate.opsForValue().get(redisKey);

        // 1. Cache Hit -> Return immediately
        if (cachedData != null) {
            return Map.of("status", "COMPLETED", "data", cachedData);
        } else {
            // 2. Cache Miss -> Create and Save the Job in PostgreSQL
            SentimentJob job = new SentimentJob();
            job.setTicker(ticker.toUpperCase());
            job.setStatus(JobStatus.QUEUED);
            job.setRequestedAt(LocalDateTime.now());
            job = jobRepository.save(job);

            // 3. Construct JSON payload for the Worker
            String kafkaMessage = String.format("{\"jobId\": \"%s\", \"ticker\": \"%s\"}",
                    job.getJobId(), ticker.toUpperCase());

            System.out.println("API: Sending message to Kafka asynchronously: " + kafkaMessage);

            try {
                // REMOVED .get() here to make it fully asynchronous and non-blocking
                kafkaTemplate.send(
                        KAFKA_TOPIC,
                        job.getJobId().toString(),
                        kafkaMessage
                );

                System.out.println(" API: Handed off message to local Kafka buffer successfully!");

            } catch (Exception e) {
                System.err.println(" KAFKA SEND FAILED: " + e.getMessage());
                e.printStackTrace();
            }

            // 4. Return response to Postman instantly without waiting for the consumer
            return Map.of(
                    "status", "PROCESSING",
                    "jobId", job.getJobId().toString(),
                    "message", "Request accepted."
            );
        }
    }
    @Cacheable(value = "sentimentHistory", key = "#ticker.toUpperCase()")
    public SentimentAnalysisResult getTickerSentimentHistory(String ticker) {

        // 1. Find the latest COMPLETED job for this ticker
        SentimentJob latestJob = jobRepository.findTopByTickerAndStatusOrderByRequestedAtDesc(ticker.toUpperCase(), JobStatus.COMPLETED)
                .orElseThrow(() -> new RuntimeException("No completed sentiment analysis found for ticker: " + ticker));

        // 2. FIXED: Use findByJobId to search the foreign key column!
        SentimentResult entity = resultRepository.findByJob_JobId(latestJob.getJobId())
                .orElseThrow(() -> new RuntimeException("Result data missing for Job ID: " + latestJob.getJobId()));

        try {
            // 3. Parse the JSON string into the DTO
            return objectMapper.readValue(entity.getRawResponse(), SentimentAnalysisResult.class);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new RuntimeException("Failed to parse JSON for ticker: " + ticker, e);
        }
    }

}