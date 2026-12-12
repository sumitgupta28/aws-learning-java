package com.example.paginationlab.controller;

import com.example.paginationlab.dto.CursorPaginationDto;
import com.example.paginationlab.dto.KeysetPaginationDto;
import com.example.paginationlab.dto.OffsetPaginationDto;
import com.example.paginationlab.dto.PagePaginationDto;
import com.example.paginationlab.dto.PaginationResponse;
import com.example.paginationlab.dto.SimulateInsertRequest;
import com.example.paginationlab.dto.SimulateInsertResponse;
import com.example.paginationlab.dto.TimePaginationDto;
import com.example.paginationlab.dto.TransactionDto;
import com.example.paginationlab.service.PaginationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * REST endpoints demonstrating five pagination strategies over the same transaction dataset.
 */
@RestController
@RequestMapping("/api/v1/transactions")
@Validated
@CrossOrigin(origins = "${CORS_ALLOWED_ORIGINS:http://localhost:5179,http://localhost:5173}")
public class TransactionPaginationController {

    private final PaginationService paginationService;

    /**
     * Creates the controller.
     *
     * @param paginationService pagination coordinator
     */
    public TransactionPaginationController(final PaginationService paginationService) {
        this.paginationService = paginationService;
    }

    /**
     * Returns a direct SQL OFFSET page.
     *
     * @return offset-paginated transactions
     */
    @Operation(summary = "Query transactions with LIMIT/OFFSET pagination")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Offset page returned"))
    @GetMapping("/offset")
    public PaginationResponse<TransactionDto, OffsetPaginationDto> offset(
            @RequestParam(defaultValue = "0") final long offset,
            @RequestParam(defaultValue = "20") final int limit,
            @RequestParam(required = false) final String search,
            @RequestParam(required = false) final String category,
            @RequestParam(required = false) final String status,
            @RequestParam(defaultValue = "createdAt") final String sortBy,
            @RequestParam(defaultValue = "DESC") final String sortDir) {
        return paginationService.findOffset(offset, limit, search, category, status, sortBy, sortDir);
    }

    /**
     * Returns a one-indexed Spring Data page.
     *
     * @return page-paginated transactions
     */
    @Operation(summary = "Query transactions with one-indexed page pagination")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Numbered page returned"))
    @GetMapping("/page")
    public PaginationResponse<TransactionDto, PagePaginationDto> page(
            @RequestParam(defaultValue = "1") final int page,
            @RequestParam(defaultValue = "20") final int pageSize,
            @RequestParam(required = false) final String search,
            @RequestParam(required = false) final String category,
            @RequestParam(required = false) final String status,
            @RequestParam(defaultValue = "createdAt") final String sortBy,
            @RequestParam(defaultValue = "DESC") final String sortDir) {
        return paginationService.findPage(page, pageSize, search, category, status, sortBy, sortDir);
    }

    /**
     * Returns an HMAC-authenticated cursor page.
     *
     * @return cursor-paginated transactions
     */
    @Operation(summary = "Query transactions with opaque signed cursor pagination")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cursor page returned"),
            @ApiResponse(responseCode = "400", description = "Cursor is invalid")
    })
    @GetMapping("/cursor")
    public PaginationResponse<TransactionDto, CursorPaginationDto> cursor(
            @RequestParam(required = false) final String cursor,
            @RequestParam(defaultValue = "NEXT") final String direction,
            @RequestParam(defaultValue = "20") final int limit,
            @RequestParam(required = false) final String search,
            @RequestParam(required = false) final String category,
            @RequestParam(required = false) final String status) {
        return paginationService.findCursor(cursor, direction, limit, search, category, status);
    }

    /**
     * Returns an id keyset page.
     *
     * @return keyset-paginated transactions
     */
    @Operation(summary = "Query transactions by an indexed id seek")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Keyset page returned"))
    @GetMapping("/keyset")
    public PaginationResponse<TransactionDto, KeysetPaginationDto> keyset(
            @RequestParam(required = false) final Long sinceId,
            @RequestParam(required = false) final Long beforeId,
            @RequestParam(defaultValue = "20") final int limit,
            @RequestParam(required = false) final String search,
            @RequestParam(required = false) final String category,
            @RequestParam(required = false) final String status) {
        return paginationService.findKeyset(sinceId, beforeId, limit, search, category, status);
    }

    /**
     * Returns a descending bounded time window.
     *
     * @return time-paginated transactions
     */
    @Operation(summary = "Query a time window using a timestamp and id tie-breaker")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Time window returned"))
    @GetMapping("/time")
    public PaginationResponse<TransactionDto, TimePaginationDto> time(
            @RequestParam(required = false) final Instant startTime,
            @RequestParam(required = false) final Instant endTime,
            @RequestParam(required = false) final Long tieBreakerId,
            @RequestParam(defaultValue = "20") final int limit,
            @RequestParam(required = false) final String search,
            @RequestParam(required = false) final String category,
            @RequestParam(required = false) final String status) {
        return paginationService.findTimeWindow(
                startTime, endTime, tieBreakerId, limit, search, category, status);
    }

    /**
     * Inserts a new transaction for live-shift demonstrations.
     *
     * @param request optional transaction values
     * @return inserted transaction identity
     */
    @Operation(summary = "Simulate a live insert at the start of the feed")
    @ApiResponses(@ApiResponse(responseCode = "201", description = "Transaction inserted"))
    @PostMapping("/simulate-insert")
    @ResponseStatus(HttpStatus.CREATED)
    public SimulateInsertResponse simulateInsert(@RequestBody(required = false) @Valid final SimulateInsertRequest request) {
        return paginationService.simulateInsert(request);
    }
}
