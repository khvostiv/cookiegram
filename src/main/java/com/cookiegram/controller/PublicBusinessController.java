package com.cookiegram.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.BusinessHours;
import com.cookiegram.service.BusinessSettingsService;

/**
 * Provides publicly accessible Cookiegram business information.
 *
 * Allows customers to view operating hours, business status,
 * and fulfilment availability without authentication.
 *
 */
@RestController
@RequestMapping("/api/business")
public class PublicBusinessController {

    private final BusinessSettingsService settingsService;

    /**
     * Constructs the public business controller.
     *
     * @param settingsService service for business settings
     */
    public PublicBusinessController(
            BusinessSettingsService settingsService) {

        this.settingsService = settingsService;
    }

    /**
     * Retrieves the current business status.
     *
     * @return public business availability information
     */
    @GetMapping("/status")
    public Map<String, Object> getStatus() {

        return settingsService.getBusinessStatus();
    }

    /**
     * Retrieves weekly business operating hours.
     *
     * @return weekly operating hours
     */
    @GetMapping("/hours")
    public List<BusinessHours> getHours() {

        return settingsService.getWeeklyHours();
    }

    /**
     * Checks availability for a requested fulfilment schedule.
     *
     * @param date requested fulfilment date
     * @param time requested fulfilment time
     * @return requested schedule availability
     */
    @GetMapping("/fulfilment-availability")
    public Map<String, Boolean> checkAvailability(
            @RequestParam LocalDate date,
            @RequestParam LocalTime time) {

        boolean acceptingOrders = Boolean.TRUE.equals(
                settingsService.getBusinessStatus()
                        .get("acceptingOrders"));

        return Map.of(
                "available",
                acceptingOrders
                && settingsService.isFulfilmentAvailable(
                        date, time));
    }
    
    /**
     * Retrieves public contact, about and branding information.
     *
     * @return public business information
     */
    @GetMapping("/information")
    public Map<String, Object> getPublicInformation() {

        return settingsService.getPublicInformation();
    }
}
