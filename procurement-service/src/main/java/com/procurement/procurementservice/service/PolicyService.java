package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.PolicyRuleRequest;
import com.procurement.procurementservice.dto.PolicyRuleResponse;
import com.procurement.procurementservice.dto.PolicyViolation;
import com.procurement.procurementservice.entity.ProcurementPolicyRule;
import com.procurement.procurementservice.repository.ProcurementPolicyRuleRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PolicyService {

    public static final String TYPE_AMOUNT_LIMIT = "AMOUNT_LIMIT";
    public static final String TYPE_CATEGORY_BLOCK = "CATEGORY_BLOCK";
    public static final String TYPE_VENDOR_REQUIRED = "VENDOR_REQUIRED";
    public static final String TYPE_MAVERICK_THRESHOLD = "MAVERICK_THRESHOLD";

    public static final String ACTION_BLOCK = "BLOCK";
    public static final String ACTION_WARN = "WARN";
    public static final String ACTION_HOLD = "HOLD";

    private final ProcurementPolicyRuleRepository ruleRepository;

    @Transactional(readOnly = true)
    public List<PolicyRuleResponse> list(boolean activeOnly) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<ProcurementPolicyRule> rules = activeOnly
            ? ruleRepository.findByTenantIdAndActiveTrueOrderByPriorityAsc(tenantId)
            : ruleRepository.findByTenantIdOrderByPriorityAsc(tenantId);
        return rules.stream().map(this::toResponse).toList();
    }

    @Transactional
    public PolicyRuleResponse create(PolicyRuleRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        ProcurementPolicyRule rule = new ProcurementPolicyRule();
        rule.setTenantId(tenantId);
        apply(rule, request);
        rule.setCreatedAt(LocalDateTime.now());
        rule.setUpdatedAt(LocalDateTime.now());
        return toResponse(ruleRepository.save(rule));
    }

    @Transactional
    public PolicyRuleResponse update(Long id, PolicyRuleRequest request) {
        ProcurementPolicyRule rule = ruleRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Policy rule not found"));
        apply(rule, request);
        rule.setUpdatedAt(LocalDateTime.now());
        return toResponse(ruleRepository.save(rule));
    }

    @Transactional
    public void deactivate(Long id) {
        ProcurementPolicyRule rule = ruleRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Policy rule not found"));
        rule.setActive(false);
        rule.setUpdatedAt(LocalDateTime.now());
        ruleRepository.save(rule);
    }

    /**
     * Evaluate active policies. Throws on first BLOCK. Returns WARN/HOLD violations.
     */
    @Transactional(readOnly = true)
    public List<PolicyViolation> evaluate(Long tenantId, BigDecimal amount, String department,
                                          String category, String costCenter,
                                          Long vendorId, boolean hasContract) {
        List<PolicyViolation> hits = new ArrayList<>();
        for (ProcurementPolicyRule rule : ruleRepository.findByTenantIdAndActiveTrueOrderByPriorityAsc(tenantId)) {
            if (!matches(rule, amount, department, category, costCenter, vendorId, hasContract)) {
                continue;
            }
            PolicyViolation v = PolicyViolation.builder()
                .ruleId(rule.getId())
                .ruleName(rule.getName())
                .ruleType(rule.getRuleType())
                .action(rule.getAction())
                .message(rule.getMessage() != null ? rule.getMessage()
                    : defaultMessage(rule))
                .build();
            if (ACTION_BLOCK.equalsIgnoreCase(rule.getAction())) {
                throw new RuntimeException("Policy blocked: " + v.getMessage());
            }
            hits.add(v);
        }
        return hits;
    }

    private boolean matches(ProcurementPolicyRule rule, BigDecimal amount, String department,
                            String category, String costCenter, Long vendorId, boolean hasContract) {
        if (!dimOk(rule.getMatchDepartment(), department)) return false;
        if (!dimOk(rule.getMatchCategory(), category)) return false;
        if (!dimOk(rule.getMatchCostCenter(), costCenter)) return false;

        BigDecimal amt = amount != null ? amount : BigDecimal.ZERO;
        if (rule.getMatchAmountMin() != null && amt.compareTo(rule.getMatchAmountMin()) < 0) return false;
        if (rule.getMatchAmountMax() != null && amt.compareTo(rule.getMatchAmountMax()) > 0) return false;

        String type = rule.getRuleType() != null ? rule.getRuleType().toUpperCase() : "";
        return switch (type) {
            case TYPE_AMOUNT_LIMIT -> true; // amount bounds already applied
            case TYPE_CATEGORY_BLOCK -> rule.getMatchCategory() != null && !rule.getMatchCategory().isBlank();
            case TYPE_VENDOR_REQUIRED -> vendorId == null;
            case TYPE_MAVERICK_THRESHOLD ->
                Boolean.TRUE.equals(rule.getRequireContract()) && !hasContract;
            default -> true;
        };
    }

    private static boolean dimOk(String ruleVal, String docVal) {
        if (ruleVal == null || ruleVal.isBlank()) return true;
        if (docVal == null || docVal.isBlank()) return false;
        return ruleVal.trim().equalsIgnoreCase(docVal.trim());
    }

    private static String defaultMessage(ProcurementPolicyRule rule) {
        return "Policy '" + rule.getName() + "' triggered (" + rule.getRuleType() + ")";
    }

    private void apply(ProcurementPolicyRule rule, PolicyRuleRequest request) {
        rule.setName(request.getName());
        rule.setRuleType(request.getRuleType().trim().toUpperCase());
        rule.setAction(request.getAction().trim().toUpperCase());
        if (request.getActive() != null) rule.setActive(request.getActive());
        rule.setPriority(request.getPriority() != null ? request.getPriority() : 100);
        rule.setMatchAmountMin(request.getMatchAmountMin());
        rule.setMatchAmountMax(request.getMatchAmountMax());
        rule.setMatchCategory(blankToNull(request.getMatchCategory()));
        rule.setMatchDepartment(blankToNull(request.getMatchDepartment()));
        rule.setMatchCostCenter(blankToNull(request.getMatchCostCenter()));
        rule.setRequireContract(request.getRequireContract());
        rule.setMessage(request.getMessage());
    }

    private PolicyRuleResponse toResponse(ProcurementPolicyRule rule) {
        return PolicyRuleResponse.builder()
            .id(rule.getId())
            .name(rule.getName())
            .ruleType(rule.getRuleType())
            .action(rule.getAction())
            .active(rule.isActive())
            .priority(rule.getPriority())
            .matchAmountMin(rule.getMatchAmountMin())
            .matchAmountMax(rule.getMatchAmountMax())
            .matchCategory(rule.getMatchCategory())
            .matchDepartment(rule.getMatchDepartment())
            .matchCostCenter(rule.getMatchCostCenter())
            .requireContract(rule.getRequireContract())
            .message(rule.getMessage())
            .createdAt(rule.getCreatedAt())
            .updatedAt(rule.getUpdatedAt())
            .build();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
