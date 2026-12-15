package br.com.mozarts.platform.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StatusController {
    @GetMapping("/api/v1/status")
    public StatusResponse status() {
        return new StatusResponse("mozarts-api", "v1");
    }

    public record StatusResponse(String service, String apiVersion) {}
}
