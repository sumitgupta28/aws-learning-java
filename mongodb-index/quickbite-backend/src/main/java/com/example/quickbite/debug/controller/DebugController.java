package com.example.quickbite.debug.controller;

import com.example.quickbite.debug.dto.IndexResponse;
import com.example.quickbite.debug.service.IndexInspectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Diagnostic endpoints. */
@RestController
@RequestMapping("/api/debug")
@RequiredArgsConstructor
public class DebugController {

    private final IndexInspectionService service;

    /**
     * Returns the active index metadata of all four collections.
     *
     * @return indexes
     */
    @Operation(summary = "Inspect live MongoDB indexes")
    @ApiResponse(responseCode = "200", description = "Active indexes")
    @GetMapping("/indexes")
    public List<IndexResponse> indexes() {
        return service.inspect();
    }
}
