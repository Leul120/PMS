package com.procurement.deliveryinvoiceservice.controller;

import com.procurement.deliveryinvoiceservice.dto.MatchToleranceRequest;
import com.procurement.deliveryinvoiceservice.dto.MatchToleranceResponse;
import com.procurement.deliveryinvoiceservice.service.MatchToleranceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/settings/match-tolerance")
@RequiredArgsConstructor
public class MatchToleranceController {

    private final MatchToleranceService matchToleranceService;

    @GetMapping
    public ResponseEntity<MatchToleranceResponse> get() {
        return ResponseEntity.ok(matchToleranceService.getForCurrentTenant());
    }

    @PutMapping
    public ResponseEntity<MatchToleranceResponse> upsert(@Valid @RequestBody MatchToleranceRequest request) {
        return ResponseEntity.ok(matchToleranceService.upsert(request));
    }
}
