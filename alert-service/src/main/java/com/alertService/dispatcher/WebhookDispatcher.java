package com.alertService.dispatcher;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookDispatcher {

    private final RestTemplate restTemplate;

    public void send(String url, Map<String, Object> payload) {
        int maxAttempts = 3;
        long delayMs = 1000;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                ResponseEntity<String> response = restTemplate.postForEntity(url, payload, String.class);

                if (response.getStatusCode().is2xxSuccessful()) {
                    return;
                }

                if (response.getStatusCode().is4xxClientError()) {
                    throw new RuntimeException("Webhook 4xx: " + response.getStatusCode());
                }

            } catch (ResourceAccessException e) {
                log.warn("Webhook timeout attempt {}/{}: {}", attempt, maxAttempts, e.getMessage());
            }

            if (attempt < maxAttempts) {
                try { Thread.sleep(delayMs); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                delayMs *= 2;
            }
        }

        throw new RuntimeException("Webhook failed after " + maxAttempts + " attempts: " + url);
    }
}

