package com.example.filterdemo.fintech.controller;

import com.example.filterdemo.common.RedisKeyView;
import com.example.filterdemo.fintech.dto.BlockRequest;
import com.example.filterdemo.fintech.dto.BlockResponse;
import com.example.filterdemo.fintech.dto.FilterStatus;
import com.example.filterdemo.fintech.dto.RemovalResponse;
import com.example.filterdemo.fintech.dto.ScreenRequest;
import com.example.filterdemo.fintech.dto.ScreenResponse;
import com.example.filterdemo.fintech.service.FintechScreeningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Exposes fintech block-list operations. */
@Slf4j
@Tag(name = "Fintech", description = "Bloom-filter account and transaction screening")
@RestController
@RequestMapping("/api/fintech")
public class FintechController {

    private final FintechScreeningService screeningService;

    /**
     * Creates the controller.
     *
     * @param screeningService fintech screening service
     */
    public FintechController(final FintechScreeningService screeningService) {
        this.screeningService = screeningService;
    }

    /**
     * Screens a merchant and card number without exposing the auxiliary set.
     *
     * @param request merchant and card-number request
     * @return screening result
     */
    @Operation(summary = "Authorize a merchant and card number")
    @ApiResponse(responseCode = "200", description = "Identifier screened")
    @ApiResponse(responseCode = "400", description = "Invalid request")
    @PostMapping("/screen")
    public ScreenResponse screen(@Valid @RequestBody final ScreenRequest request) {
        log.debug("Screening fintech identifier");
        return screeningService.screen(request.merchantId(), request.cardNumber());
    }

    /**
     * Adds a merchant, card number, or both to the block list.
     *
     * @param request merchant and card-number request
     * @return block insertion result
     */
    @Operation(summary = "Add merchant or card-number bans")
    @ApiResponse(responseCode = "201", description = "Ban added to block-list structures")
    @ApiResponse(responseCode = "400", description = "Invalid request")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/block")
    public BlockResponse block(@Valid @RequestBody final BlockRequest request) {
        log.info("Blocking fintech identifier");
        return screeningService.block(request.merchantId(), request.cardNumber());
    }

    /**
     * Removes a merchant, card number, or both from the block list.
     *
     * @param request merchant and card-number request
     * @return block removal result
     */
    @Operation(summary = "Remove merchant or card-number bans")
    @ApiResponse(responseCode = "200", description = "Ban removed from block-list structures")
    @ApiResponse(responseCode = "400", description = "Invalid request")
    @DeleteMapping("/block")
    public RemovalResponse remove(@Valid @RequestBody final BlockRequest request) {
        log.info("Removing fintech identifier from block list");
        return screeningService.remove(request.merchantId(), request.cardNumber());
    }

    /**
     * Returns Bloom-filter status.
     *
     * @return filter status
     */
    @Operation(summary = "Read Bloom-filter configuration and block count")
    @ApiResponse(responseCode = "200", description = "Current filter status")
    @GetMapping("/status")
    public FilterStatus status() {
        return screeningService.status();
    }

    /**
     * Returns a read-only view of the Redis data that manages the Bloom filter.
     *
     * @return Redis key snapshots
     */
    @Operation(summary = "Inspect the Redis keys backing the Bloom filter")
    @ApiResponse(responseCode = "200", description = "Redis key snapshots")
    @GetMapping("/redis")
    public List<RedisKeyView> redisState() {
        return screeningService.redisState();
    }
}
