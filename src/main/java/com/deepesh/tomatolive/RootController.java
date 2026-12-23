package com.deepesh.tomatolive;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class RootController {

    @GetMapping("/")
    public Map<String, String> home() {
        return Map.of(
                "service", "Tomato Live API",
                "status", "UP",
                "message", "Backend is running"
        );
    }
}