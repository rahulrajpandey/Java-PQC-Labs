package com.settlesafe.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class StatusController {
    @GetMapping("/status")
    public Map<String, String> status() {
        return Map.of(
                "application", "SettleSafe",
                "milestone", "ch01-baseline",
                "message", "Educational baseline is running"
        );
    }
}
