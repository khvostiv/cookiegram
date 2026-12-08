package com.cookiegram.controller;

import com.cookiegram.service.BusinessSettingsService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@AllArgsConstructor
public class AboutController {
    private final BusinessSettingsService settingsService;

    @GetMapping("/about-us")
    public String aboutUs(Model model) {
        model.addAttribute("info", settingsService.getPublicInformation());
        return "about-us";
    }
}