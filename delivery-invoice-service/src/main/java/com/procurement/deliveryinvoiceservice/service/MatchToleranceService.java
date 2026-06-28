package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.MatchToleranceRequest;
import com.procurement.deliveryinvoiceservice.dto.MatchToleranceResponse;
import com.procurement.deliveryinvoiceservice.entity.MatchToleranceSettings;
import com.procurement.deliveryinvoiceservice.repository.MatchToleranceSettingsRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class MatchToleranceService {

    private final MatchToleranceSettingsRepository repository;

    @Transactional(readOnly = true)
    public MatchToleranceSettings getEffective(Long tenantId) {
        return repository.findByTenantId(tenantId).orElseGet(() -> defaults(tenantId));
    }

    @Transactional(readOnly = true)
    public MatchToleranceResponse getForCurrentTenant() {
        Long tenantId = TenantContext.requireCurrentTenant();
        return toResponse(getEffective(tenantId));
    }

    @Transactional
    public MatchToleranceResponse upsert(MatchToleranceRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        MatchToleranceSettings settings = repository.findByTenantId(tenantId)
            .orElseGet(() -> {
                MatchToleranceSettings s = new MatchToleranceSettings();
                s.setTenantId(tenantId);
                return s;
            });
        settings.setQuantityTolerancePercent(nonNeg(request.getQuantityTolerancePercent()));
        settings.setPriceTolerancePercent(nonNeg(request.getPriceTolerancePercent()));
        settings.setAmountTolerancePercent(nonNeg(
            request.getAmountTolerancePercent() != null
                ? request.getAmountTolerancePercent()
                : request.getPriceTolerancePercent()));
        settings.setUpdatedAt(LocalDateTime.now());
        return toResponse(repository.save(settings));
    }

    public static boolean withinTolerance(BigDecimal expected, BigDecimal actual, BigDecimal percent) {
        if (expected == null || actual == null) return false;
        BigDecimal pct = percent != null ? percent : BigDecimal.ZERO;
        if (pct.compareTo(BigDecimal.ZERO) <= 0) {
            return expected.compareTo(actual) == 0;
        }
        BigDecimal allowed = expected.abs().multiply(pct)
            .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        return expected.subtract(actual).abs().compareTo(allowed) <= 0;
    }

    private static MatchToleranceSettings defaults(Long tenantId) {
        MatchToleranceSettings s = new MatchToleranceSettings();
        s.setTenantId(tenantId);
        s.setQuantityTolerancePercent(BigDecimal.ZERO);
        s.setPriceTolerancePercent(BigDecimal.ZERO);
        s.setAmountTolerancePercent(BigDecimal.ZERO);
        return s;
    }

    private static BigDecimal nonNeg(BigDecimal v) {
        if (v == null) return BigDecimal.ZERO;
        return v.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : v;
    }

    private static MatchToleranceResponse toResponse(MatchToleranceSettings s) {
        return MatchToleranceResponse.builder()
            .tenantId(s.getTenantId())
            .quantityTolerancePercent(s.getQuantityTolerancePercent())
            .priceTolerancePercent(s.getPriceTolerancePercent())
            .amountTolerancePercent(s.getAmountTolerancePercent())
            .build();
    }
}
