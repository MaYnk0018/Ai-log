package com.alertService.controller;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.alertService.entity.AlertEvent;
import com.alertService.repository.AlertEventRepository;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/alert-events")
@RequiredArgsConstructor
public class AlertEventController {

    private final AlertEventRepository alertEventRepository;

    @GetMapping
    public List<AlertEvent> listEvents() {
        return alertEventRepository.findAll(Sort.by(Sort.Direction.DESC, "firedAt"));
    }
}
