package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.ApprovalMode;
import com.procurement.procurementservice.domain.WorkflowEntityType;
import com.procurement.procurementservice.dto.WorkflowContextDto;
import com.procurement.procurementservice.dto.WorkflowDefinitionDto;
import com.procurement.procurementservice.dto.WorkflowDefinitionRequest;
import com.procurement.procurementservice.dto.WorkflowMatchContext;
import com.procurement.procurementservice.dto.WorkflowStepDto;
import com.procurement.procurementservice.entity.ApprovalWorkflowDefinition;
import com.procurement.procurementservice.entity.ApprovalWorkflowStep;
import com.procurement.procurementservice.repository.ApprovalWorkflowDefinitionRepository;
import com.procurement.procurementservice.repository.ApprovalWorkflowStepRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class WorkflowEngineService {

    private final ApprovalWorkflowDefinitionRepository definitionRepository;
    private final ApprovalWorkflowStepRepository stepRepository;
    private final DelegationService delegationService;

    @Transactional(readOnly = true)
    public ApprovalWorkflowDefinition getActiveDefinition(Long tenantId, String entityType) {
        return definitionRepository.findByTenantIdAndEntityTypeAndActiveTrue(tenantId, entityType)
            .orElseGet(() -> ensureDefault(tenantId, entityType));
    }

    @Transactional
    public ApprovalWorkflowDefinition ensureDefault(Long tenantId, String entityType) {
        var existing = definitionRepository.findByTenantIdAndEntityTypeAndActiveTrue(tenantId, entityType);
        if (existing.isPresent()) return existing.get();

        ApprovalWorkflowDefinition def = new ApprovalWorkflowDefinition();
        def.setTenantId(tenantId);
        def.setEntityType(entityType);
        def.setActive(true);
        def.setName(switch (entityType != null ? entityType : "") {
            case WorkflowEntityType.REQUISITION -> "Requisition approval (configure in Settings)";
            case WorkflowEntityType.PURCHASE_ORDER -> "PO approval (configure in Settings)";
            case WorkflowEntityType.INVENTORY_ADJUSTMENT -> "Inventory adjustment (configure in Settings)";
            default -> "Workflow (configure in Settings)";
        });
        def.setApprovalMode(ApprovalMode.defaultForEntity(entityType));
        def.setAutoApproveBelowAmount(new BigDecimal("999999999999"));
        def = definitionRepository.save(def);
        log.info("Created empty workflow shell {} for tenant {}", entityType, tenantId);
        return def;
    }

    @Transactional(readOnly = true)
    public List<ApprovalWorkflowStep> loadSteps(Long workflowId) {
        return stepRepository.findByWorkflowIdOrderByStepOrderAsc(workflowId);
    }

    @Transactional(readOnly = true)
    public List<ApprovalWorkflowStep> applicableSteps(Long tenantId, String entityType, BigDecimal amount) {
        return applicableSteps(tenantId, entityType, amount, null);
    }

    @Transactional(readOnly = true)
    public List<ApprovalWorkflowStep> applicableSteps(Long tenantId, String entityType, BigDecimal amount,
                                                      WorkflowMatchContext match) {
        ApprovalWorkflowDefinition def = getActiveDefinition(tenantId, entityType);
        BigDecimal amt = amount != null ? amount : BigDecimal.ZERO;
        return loadSteps(def.getId()).stream()
            .filter(s -> amt.compareTo(s.getTriggerMinAmount()) >= 0)
            .filter(s -> matchesDimension(s.getMatchDepartment(), match != null ? match.getDepartment() : null))
            .filter(s -> matchesDimension(s.getMatchCategory(), match != null ? match.getCategory() : null))
            .filter(s -> matchesDimension(s.getMatchCostCenter(), match != null ? match.getCostCenter() : null))
            .sorted(Comparator.comparing(ApprovalWorkflowStep::getStepOrder))
            .collect(Collectors.toList());
    }

    /** Step matcher: null/blank rule = any; otherwise case-insensitive equals. */
    private static boolean matchesDimension(String ruleValue, String documentValue) {
        if (ruleValue == null || ruleValue.isBlank()) return true;
        if (documentValue == null || documentValue.isBlank()) return false;
        return ruleValue.trim().equalsIgnoreCase(documentValue.trim());
    }

    @Transactional(readOnly = true)
    public int requiredMaxLevel(Long tenantId, String entityType, BigDecimal amount) {
        return requiredMaxLevel(tenantId, entityType, amount, null);
    }

    @Transactional(readOnly = true)
    public int requiredMaxLevel(Long tenantId, String entityType, BigDecimal amount,
                                WorkflowMatchContext match) {
        return applicableSteps(tenantId, entityType, amount, match).stream()
            .mapToInt(ApprovalWorkflowStep::getStepOrder)
            .max()
            .orElse(1);
    }

    @Transactional(readOnly = true)
    public String requiredRoleForLevel(Long tenantId, String entityType, BigDecimal amount, int level) {
        return requiredRoleForLevel(tenantId, entityType, amount, level, null);
    }

    @Transactional(readOnly = true)
    public String requiredRoleForLevel(Long tenantId, String entityType, BigDecimal amount, int level,
                                       WorkflowMatchContext match) {
        List<ApprovalWorkflowStep> steps = applicableSteps(tenantId, entityType, amount, match);
        return steps.stream()
            .filter(s -> s.getStepOrder().equals(level))
            .map(ApprovalWorkflowStep::getApproverRole)
            .findFirst()
            .orElse(steps.isEmpty() ? null : steps.get(steps.size() - 1).getApproverRole());
    }

    @Transactional(readOnly = true)
    public String requiredTierApproverRole(Long tenantId, String entityType, BigDecimal amount) {
        return requiredTierApproverRole(tenantId, entityType, amount, null);
    }

    @Transactional(readOnly = true)
    public String requiredTierApproverRole(Long tenantId, String entityType, BigDecimal amount,
                                           WorkflowMatchContext match) {
        ApprovalWorkflowDefinition def = getActiveDefinition(tenantId, entityType);
        BigDecimal amt = amount != null ? amount : BigDecimal.ZERO;
        if (def.getAutoApproveBelowAmount() != null
                && amt.compareTo(def.getAutoApproveBelowAmount()) < 0) {
            return null;
        }
        return applicableSteps(tenantId, entityType, amount, match).stream()
            .max(Comparator.comparing(ApprovalWorkflowStep::getTriggerMinAmount))
            .map(ApprovalWorkflowStep::getApproverRole)
            .orElse(null);
    }

    @Transactional(readOnly = true)
    public boolean isAutoApproved(Long tenantId, String entityType, BigDecimal amount) {
        ApprovalWorkflowDefinition def = getActiveDefinition(tenantId, entityType);
        BigDecimal amt = amount != null ? amount : BigDecimal.ZERO;
        return def.getAutoApproveBelowAmount() != null
            && amt.compareTo(def.getAutoApproveBelowAmount()) < 0;
    }

    @Transactional(readOnly = true)
    public String requiredPoApproverRole(Long tenantId, BigDecimal amount) {
        return requiredTierApproverRole(tenantId, WorkflowEntityType.PURCHASE_ORDER, amount);
    }

    @Transactional(readOnly = true)
    public boolean isPoAutoApproved(Long tenantId, BigDecimal amount) {
        return isAutoApproved(tenantId, WorkflowEntityType.PURCHASE_ORDER, amount);
    }

    @Transactional(readOnly = true)
    public boolean isSequential(Long tenantId, String entityType) {
        return ApprovalMode.isSequential(effectiveMode(getActiveDefinition(tenantId, entityType)));
    }

    @Transactional(readOnly = true)
    public boolean isParallel(Long tenantId, String entityType) {
        return ApprovalMode.isParallel(effectiveMode(getActiveDefinition(tenantId, entityType)));
    }

    private String effectiveMode(ApprovalWorkflowDefinition def) {
        if (def.getApprovalMode() == null || def.getApprovalMode().isBlank()) {
            return ApprovalMode.defaultForEntity(def.getEntityType());
        }
        return ApprovalMode.normalize(def.getApprovalMode());
    }

    /**
     * Role (or delegated role) may approve at the given level / mode.
     * For PARALLEL, {@code pendingRoles} lists roles still outstanding; any matching role may act.
     */
    @Transactional(readOnly = true)
    public boolean canApprove(Long tenantId, String entityType, BigDecimal amount,
                              int currentLevel, String approverRole, Long approverUserId,
                              Set<String> pendingParallelRoles) {
        return canApprove(tenantId, entityType, amount, currentLevel, approverRole,
            approverUserId, pendingParallelRoles, null);
    }

    @Transactional(readOnly = true)
    public boolean canApprove(Long tenantId, String entityType, BigDecimal amount,
                              int currentLevel, String approverRole, Long approverUserId,
                              Set<String> pendingParallelRoles, WorkflowMatchContext match) {
        if ("SUPER_ADMIN".equals(approverRole)) {
            return true;
        }
        ApprovalWorkflowDefinition def = getActiveDefinition(tenantId, entityType);
        String mode = effectiveMode(def);

        if (ApprovalMode.isParallel(mode)) {
            Set<String> pending = pendingParallelRoles != null
                ? pendingParallelRoles
                : pendingParallelRoles(tenantId, entityType, amount, Set.of(), match);
            if (pending.isEmpty()) return false;
            return pending.stream().anyMatch(r ->
                roleMatchesOrDelegated(tenantId, approverUserId, approverRole, r, entityType));
        }

        if (ApprovalMode.isSequential(mode)) {
            String required = requiredRoleForLevel(tenantId, entityType, amount, currentLevel, match);
            return roleMatchesOrDelegated(tenantId, approverUserId, approverRole, required, entityType);
        }

        String required = requiredTierApproverRole(tenantId, entityType, amount, match);
        return roleMatchesOrDelegated(tenantId, approverUserId, approverRole, required, entityType);
    }

    /** Back-compat overload without user/delegation. */
    @Transactional(readOnly = true)
    public boolean canApprove(Long tenantId, String entityType, BigDecimal amount,
                              int currentLevel, String approverRole) {
        return canApprove(tenantId, entityType, amount, currentLevel, approverRole, null, null, null);
    }

    private boolean roleMatchesOrDelegated(Long tenantId, Long userId, String callerRole,
                                           String requiredRole, String entityType) {
        if (requiredRole == null) return false;
        if (requiredRole.equalsIgnoreCase(callerRole)) return true;
        return userId != null
            && delegationService.canActAsRole(tenantId, userId, requiredRole, entityType);
    }

    @Transactional(readOnly = true)
    public Set<String> pendingParallelRoles(Long tenantId, String entityType, BigDecimal amount,
                                            Set<String> alreadyApprovedRoles) {
        return pendingParallelRoles(tenantId, entityType, amount, alreadyApprovedRoles, null);
    }

    @Transactional(readOnly = true)
    public Set<String> pendingParallelRoles(Long tenantId, String entityType, BigDecimal amount,
                                            Set<String> alreadyApprovedRoles, WorkflowMatchContext match) {
        Set<String> required = applicableSteps(tenantId, entityType, amount, match).stream()
            .map(ApprovalWorkflowStep::getApproverRole)
            .filter(r -> r != null && !r.isBlank())
            .map(String::toUpperCase)
            .collect(Collectors.toSet());
        if (alreadyApprovedRoles != null) {
            Set<String> done = alreadyApprovedRoles.stream()
                .filter(r -> r != null)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());
            required.removeAll(done);
        }
        return required;
    }

    @Transactional(readOnly = true)
    public WorkflowContextDto buildContext(Long tenantId, String entityType,
                                           BigDecimal amount, Integer currentLevel) {
        return buildContext(tenantId, entityType, amount, currentLevel, null, null);
    }

    @Transactional(readOnly = true)
    public WorkflowContextDto buildContext(Long tenantId, String entityType,
                                           BigDecimal amount, Integer currentLevel,
                                           Set<String> pendingParallelRoles) {
        return buildContext(tenantId, entityType, amount, currentLevel, pendingParallelRoles, null);
    }

    @Transactional(readOnly = true)
    public WorkflowContextDto buildContext(Long tenantId, String entityType,
                                           BigDecimal amount, Integer currentLevel,
                                           Set<String> pendingParallelRoles, WorkflowMatchContext match) {
        ApprovalWorkflowDefinition def = getActiveDefinition(tenantId, entityType);
        String mode = effectiveMode(def);
        boolean sequential = ApprovalMode.isSequential(mode);
        boolean parallel = ApprovalMode.isParallel(mode);
        List<ApprovalWorkflowStep> steps = applicableSteps(tenantId, entityType, amount, match);
        int maxLevel = requiredMaxLevel(tenantId, entityType, amount, match);
        int level = currentLevel != null && currentLevel > 0 ? currentLevel : 1;
        boolean autoApproved = isAutoApproved(tenantId, entityType, amount);

        String requiredRole;
        if (autoApproved) {
            requiredRole = null;
        } else if (parallel) {
            Set<String> pending = pendingParallelRoles != null
                ? pendingParallelRoles
                : pendingParallelRoles(tenantId, entityType, amount, Set.of(), match);
            requiredRole = pending.isEmpty() ? null : String.join(", ", pending);
        } else if (sequential) {
            requiredRole = requiredRoleForLevel(tenantId, entityType, amount, level, match);
        } else {
            requiredRole = requiredTierApproverRole(tenantId, entityType, amount, match);
        }

        return WorkflowContextDto.builder()
            .entityType(entityType)
            .workflowName(def.getName())
            .approvalMode(mode)
            .currentLevel(level)
            .requiredMaxLevel(maxLevel)
            .requiredApproverRole(requiredRole)
            .pendingApproverRoles(parallel && pendingParallelRoles != null
                ? pendingParallelRoles.stream().sorted().toList() : null)
            .applicableSteps(steps.stream().map(this::toDto).toList())
            .autoApproved(autoApproved)
            .build();
    }

    @Transactional(readOnly = true)
    public List<WorkflowDefinitionDto> listDefinitions(Long tenantId) {
        return definitionRepository.findByTenantIdOrderByEntityTypeAscNameAsc(tenantId).stream()
            .map(this::toDefinitionDto)
            .toList();
    }

    @Transactional
    public WorkflowDefinitionDto upsertDefinition(Long tenantId, WorkflowDefinitionRequest request) {
        ApprovalWorkflowDefinition def;
        if (request.getEntityType() == null) {
            throw new IllegalArgumentException("entityType is required");
        }
        var active = definitionRepository.findByTenantIdAndEntityTypeAndActiveTrue(tenantId, request.getEntityType());
        def = active.orElseGet(ApprovalWorkflowDefinition::new);
        def.setTenantId(tenantId);
        def.setEntityType(request.getEntityType());
        def.setName(request.getName() != null ? request.getName() : def.getName());
        if (request.getActive() != null) def.setActive(request.getActive());
        if (request.getAutoApproveBelowAmount() != null) {
            def.setAutoApproveBelowAmount(request.getAutoApproveBelowAmount());
        }
        if (request.getApprovalMode() != null && !request.getApprovalMode().isBlank()) {
            def.setApprovalMode(ApprovalMode.normalize(request.getApprovalMode()));
        } else if (def.getApprovalMode() == null || def.getApprovalMode().isBlank()) {
            def.setApprovalMode(ApprovalMode.defaultForEntity(request.getEntityType()));
        }
        if (request.getRemindAfterHours() != null) {
            def.setRemindAfterHours(request.getRemindAfterHours());
        }
        if (request.getEscalateAfterHours() != null) {
            def.setEscalateAfterHours(request.getEscalateAfterHours());
        }
        if (request.getEscalateToRole() != null) {
            def.setEscalateToRole(request.getEscalateToRole().isBlank() ? null : request.getEscalateToRole().trim());
        }
        def.setUpdatedAt(LocalDateTime.now());
        def = definitionRepository.save(def);

        if (request.getSteps() != null) {
            stepRepository.deleteByWorkflowId(def.getId());
            int order = 1;
            for (WorkflowStepDto sd : request.getSteps()) {
                ApprovalWorkflowStep step = new ApprovalWorkflowStep();
                step.setTenantId(tenantId);
                step.setWorkflowId(def.getId());
                step.setStepOrder(sd.getStepOrder() != null ? sd.getStepOrder() : order++);
                step.setApproverRole(sd.getApproverRole());
                step.setTriggerMinAmount(sd.getTriggerMinAmount() != null
                    ? sd.getTriggerMinAmount() : BigDecimal.ZERO);
                step.setLabel(sd.getLabel());
                step.setMatchDepartment(blankToNull(sd.getMatchDepartment()));
                step.setMatchCategory(blankToNull(sd.getMatchCategory()));
                step.setMatchCostCenter(blankToNull(sd.getMatchCostCenter()));
                stepRepository.save(step);
            }
        }
        return toDefinitionDto(def);
    }

    @Transactional
    public void seedDefaultsForTenant(Long tenantId) {
        ensureDefault(tenantId, WorkflowEntityType.REQUISITION);
        ensureDefault(tenantId, WorkflowEntityType.PURCHASE_ORDER);
        ensureDefault(tenantId, WorkflowEntityType.INVENTORY_ADJUSTMENT);
    }

    private WorkflowDefinitionDto toDefinitionDto(ApprovalWorkflowDefinition def) {
        return WorkflowDefinitionDto.builder()
            .id(def.getId())
            .entityType(def.getEntityType())
            .name(def.getName())
            .active(def.isActive())
            .autoApproveBelowAmount(def.getAutoApproveBelowAmount())
            .approvalMode(effectiveMode(def))
            .remindAfterHours(def.getRemindAfterHours())
            .escalateAfterHours(def.getEscalateAfterHours())
            .escalateToRole(def.getEscalateToRole())
            .steps(loadSteps(def.getId()).stream().map(this::toDto).toList())
            .build();
    }

    private WorkflowStepDto toDto(ApprovalWorkflowStep s) {
        return WorkflowStepDto.builder()
            .stepOrder(s.getStepOrder())
            .approverRole(s.getApproverRole())
            .triggerMinAmount(s.getTriggerMinAmount())
            .label(s.getLabel())
            .matchDepartment(s.getMatchDepartment())
            .matchCategory(s.getMatchCategory())
            .matchCostCenter(s.getMatchCostCenter())
            .build();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
