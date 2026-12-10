package com.geopulse.dispatch.controller;

import com.geopulse.dispatch.dto.ApiDtos;
import com.geopulse.dispatch.service.IndexLabService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** REST endpoints for index catalog and DDL lab operations. */
@Slf4j
@RestController
@RequestMapping("/api/indexes")
public class IndexController {
    private final IndexLabService indexLabService;

    /** Creates the controller. */
    public IndexController(IndexLabService indexLabService) {
        this.indexLabService = indexLabService;
    }

    /** Lists managed index definitions and live status. */
    @GetMapping
    public List<ApiDtos.IndexDefinition> findAll() {
        return indexLabService.findAll();
    }

    /** Creates a managed index. */
    @PostMapping("/{indexName}/enable")
    public ResponseEntity<ApiDtos.LabActionResponse> enable(@PathVariable String indexName) {
        log.info("Index lab: enabling index={}", indexName);
        return ResponseEntity.ok(indexLabService.enable(indexName));
    }

    /** Drops a managed index. */
    @DeleteMapping("/{indexName}")
    public ResponseEntity<ApiDtos.LabActionResponse> disable(@PathVariable String indexName) {
        log.info("Index lab: disabling index={}", indexName);
        return ResponseEntity.ok(indexLabService.disable(indexName));
    }

    /** Creates, clusters, and analyzes the event timeline table. */
    @PostMapping("/cluster-events")
    public ResponseEntity<ApiDtos.LabActionResponse> clusterEvents() {
        log.info("Index lab: clustering dispatch_events");
        return ResponseEntity.ok(indexLabService.clusterEvents());
    }
}
