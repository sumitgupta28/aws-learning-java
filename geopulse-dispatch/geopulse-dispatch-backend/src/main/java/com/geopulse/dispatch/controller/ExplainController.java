package com.geopulse.dispatch.controller;

import com.geopulse.dispatch.dto.ApiDtos;
import com.geopulse.dispatch.service.ExplainService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** REST endpoints for query presets, EXPLAIN telemetry, and geospatial results. */
@RestController
@RequestMapping("/api")
public class ExplainController {
    private final ExplainService explainService;

    /** Creates the controller. */
    public ExplainController(ExplainService explainService) {
        this.explainService = explainService;
    }

    /** Lists benchmark query presets. */
    @GetMapping("/query-presets")
    public List<ApiDtos.QueryPreset> presets() {
        return explainService.presets();
    }

    /** Runs EXPLAIN ANALYZE BUFFERS for a preset. */
    @PostMapping("/explain")
    public ApiDtos.ExplainResponse explain(@Valid @RequestBody ApiDtos.ExplainRequest request) {
        return explainService.explain(request);
    }

    /** Returns venues in a geographic radius. */
    @GetMapping("/venues/radius")
    public List<ApiDtos.VenueResponse> radius(@RequestParam double longitude,
                                               @RequestParam double latitude,
                                               @RequestParam(defaultValue = "5000") double meters,
                                               @RequestParam(defaultValue = "100") int limit) {
        return explainService.radius(longitude, latitude, meters, limit);
    }
}
