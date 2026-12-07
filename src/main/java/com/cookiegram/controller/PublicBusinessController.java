package com.cookiegram.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.BusinessHours;
import com.cookiegram.service.BusinessSettingsService;

@RestController
@RequestMapping("/api/business")
public class PublicBusinessController {

    private final BusinessSettingsService settingsService;

    public PublicBusinessController(
            BusinessSettingsService settingsService) {

        this.settingsService = settingsService;
    }

    @GetMapping("/status")
    public Map<String, Object> getStatus() {

        return settingsService.getBusinessStatus();
    }

    @GetMapping("/hours")
    public List<BusinessHours> getHours() {

        return settingsService.getWeeklyHours();
    }

    @GetMapping("/fulfilment-availability")
    public Map<String, Boolean> checkAvailability(
            @RequestParam LocalDate date,
            @RequestParam LocalTime time,
            @RequestParam(required = false) String orderMethod) {

        boolean acceptingOrders = Boolean.TRUE.equals(
                settingsService.getBusinessStatus()
                        .get("acceptingOrders"));

        if (!acceptingOrders) {

            return Map.of("available", false);
        }

        boolean available;

        if (orderMethod == null || orderMethod.isBlank()) {

            available = settingsService.isFulfilmentAvailable(
                    date, time, "Pickup")
                    || settingsService.isFulfilmentAvailable(
                            date, time, "GTA Delivery");

        } else {

            available = settingsService.isFulfilmentAvailable(
                    date, time, orderMethod);
        }

        return Map.of("available", available);
    }

    @GetMapping("/information")
    public Map<String, Object> getPublicInformation() {

        return settingsService.getPublicInformation();
    }
}