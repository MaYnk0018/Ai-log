package com.alertService.dispatcher;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SlackDispatcher {

    private final RestTemplate restTemplate;

    public void send(String webhookUrl, Map<String, Object> payload) {
        ResponseEntity<String> response = restTemplate.postForEntity(webhookUrl, payload, String.class);
        if (response.getBody() != null && response.getBody().contains("no_service")) {
            throw new RuntimeException("Slack returned no_service — check webhook URL");
        }
    }
}

