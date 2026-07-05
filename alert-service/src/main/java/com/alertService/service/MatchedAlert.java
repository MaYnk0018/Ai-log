package com.alertService.service;

import com.alertService.dto.AiResultMessage;
import com.alertService.entity.AlertRule;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class MatchedAlert {
    private final AlertRule rule;
    private final AiResultMessage msg;
}

