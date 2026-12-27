package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.ApprovalMode;
import com.procurement.procurementservice.dto.WorkflowContextDto;
import com.procurement.procurementservice.dto.WorkflowDefinitionDto;
import com.procurement.procurementservice.dto.WorkflowDefinitionRequest;
import com.procurement.procurementservice.dto.WorkflowDocumentRequirementDto;
import com.procurement.procurementservice.dto.WorkflowMatchContext;
import com.procurement.procurementservice.dto.WorkflowStateDto;
import com.procurement.procurementservice.dto.WorkflowStepDto;
import com.procurement.procurementservice.dto.WorkflowTransitionDto;
import com.procurement.procurementservice.dto.WorkflowTransitionValidationRequest;
import com.procurement.procurementservice.dto.WorkflowTransitionValidationResponse;
import com.procurement.procurementservice.entity.ApprovalWorkflowDefinition;
import com.procurement.procurementservice.entity.ApprovalWorkflowStep;
import com.procurement.procurementservice.entity.WorkflowDocumentRequirement;
import com.procurement.procurementservice.entity.WorkflowState;
import com.procurement.procurementservice.entity.WorkflowTransition;
import com.procurement.procurementservice.repository.ApprovalWorkflowDefinitionRepository;
import com.procurement.procurementservice.repository.ApprovalWorkflowStepRepository;
import com.procurement.procurementservice.repository.ProcurementAttachmentRepository;
import com.procurement.procurementservice.repository.WorkflowDocumentRequirementRepository;
import com.procurement.procurementservice.repository.WorkflowStateRepository;
import com.procurement.procurementservice.repository.WorkflowTransitionRepository;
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
    private final WorkflowStateRepository stateRepository;
    private final WorkflowTransitionRepository transitionRepository;
    private final WorkflowDocumentRequirementRepository documentRequirementRepository;
    private final ProcurementAttachmentRepository attachmentRepository;
    private final DelegationService delegationService;

    @Transactional(readOnly = true)
    public ApprovalWorkflowDefinition getActiveDefinition(Long tenantId, String entityType) {
        return definitionRepository.findFirstByTenantIdAndEntityTypeAndActiveTrue(tenantId, entityType)
            .orElseThrow(() -> new IllegalStateException(
                "No active workflow is configured for '" + entityType + "'. Configure and activate it in Settings."));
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
        return requiredTierApproverRole(tenantId, "PURCHASE_ORDER", amount);
    }

    @Transactional(readOnly = true)
    public boolean isPoAutoApproved(Long tenantId, BigDecimal amount) {
        return isAutoApproved(tenantId, "PURCHASE_ORDER", amount);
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
        if (request.getEntityType() == null || request.getEntityType().isBlank()) {
            throw new IllegalArgumentException("entityType is required");
        }
        if (request.getName() == null || request.getName().isBlank()) {
            throw new IllegalArgumentException("Workflow name is required");
        }
        if (request.getApprovalMode() == null || request.getApprovalMode().isBlank()) {
            throw new IllegalArgumentException("approvalMode is required");
        }
        String entityType = request.getEntityType().trim().toUpperCase();
        String name = request.getName().trim();
        ApprovalWorkflowDefinition def = definitionRepository
            .findByTenantIdAndEntityTypeAndName(tenantId, entityType, name)
            .orElseGet(ApprovalWorkflowDefinition::new);
        def.setTenantId(tenantId);
        def.setEntityType(entityType);
        def.setName(name);
        if (request.getActive() != null) def.setActive(request.getActive());
        if (request.getAutoApproveBelowAmount() != null) {
            def.setAutoApproveBelowAmount(request.getAutoApproveBelowAmount());
        }
        def.setApprovalMode(ApprovalMode.normalize(request.getApprovalMode()));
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

        // One active definition is selected per document type. Previous definitions remain as
        // editable history, but cannot be selected accidentally at runtime.
        if (def.isActive()) {
            Long workflowId = def.getId();
            List<ApprovalWorkflowDefinition> previousActive =
                definitionRepository.findByTenantIdAndEntityTypeAndActiveTrue(tenantId, entityType);
            previousActive.stream()
                .filter(existing -> !existing.getId().equals(workflowId))
                .forEach(existing -> {
                    existing.setActive(false);
                    existing.setUpdatedAt(LocalDateTime.now());
                });
            definitionRepository.saveAll(previousActive);
        }

        if (request.getSteps() != null) {
            stepRepository.deleteByWorkflowId(def.getId());
            int order = 1;
            for (WorkflowStepDto sd : request.getSteps()) {
                if (sd.getApproverRole() == null || sd.getApproverRole().isBlank()) {
                    throw new IllegalArgumentException("Every workflow step requires an approver role");
                }
                ApprovalWorkflowStep step = new ApprovalWorkflowStep();
                step.setTenantId(tenantId);
                step.setWorkflowId(def.getId());
                step.setStepOrder(sd.getStepOrder() != null ? sd.getStepOrder() : order++);
                step.setApproverRole(sd.getApproverRole().trim());
                step.setTriggerMinAmount(sd.getTriggerMinAmount() != null
                    ? sd.getTriggerMinAmount() : BigDecimal.ZERO);
                step.setLabel(sd.getLabel());
                step.setMatchDepartment(blankToNull(sd.getMatchDepartment()));
                step.setMatchCategory(blankToNull(sd.getMatchCategory()));
                step.setMatchCostCenter(blankToNull(sd.getMatchCostCenter()));
                stepRepository.save(step);
            }
        }
        replaceLifecycle(tenantId, def.getId(), request.getStates(), request.getTransitions());
        return toDefinitionDto(def);
    }

    private void replaceLifecycle(Long tenantId, Long workflowId, List<WorkflowStateDto> states,
                                  List<WorkflowTransitionDto> transitions) {
        if (states == null && transitions == null) return;
        List<WorkflowTransition> existingTransitions = transitionRepository.findByWorkflowIdOrderByIdAsc(workflowId);
        if (!existingTransitions.isEmpty()) {
            documentRequirementRepository.deleteByTransitionIdIn(existingTransitions.stream().map(WorkflowTransition::getId).toList());
        }
        transitionRepository.deleteByWorkflowId(workflowId);
        stateRepository.deleteByWorkflowId(workflowId);

        if (states != null) {
            int order = 1;
            for (WorkflowStateDto source : states) {
                if (source.getStateKey() == null || source.getStateKey().isBlank() || source.getLabel() == null || source.getLabel().isBlank()) {
                    throw new IllegalArgumentException("Every workflow state requires a key and label");
                }
                WorkflowState state = new WorkflowState();
                state.setTenantId(tenantId);
                state.setWorkflowId(workflowId);
                state.setStateKey(normalizeKey(source.getStateKey()));
                state.setLabel(source.getLabel().trim());
                state.setDisplayOrder(source.getDisplayOrder() != null ? source.getDisplayOrder() : order++);
                state.setInitialState(Boolean.TRUE.equals(source.getInitialState()));
                state.setTerminalState(Boolean.TRUE.equals(source.getTerminalState()));
                stateRepository.save(state);
            }
        }
        if (transitions != null) {
            for (WorkflowTransitionDto source : transitions) {
                if (source.getFromState() == null || source.getToState() == null || source.getLabel() == null || source.getLabel().isBlank()) {
                    throw new IllegalArgumentException("Every workflow transition requires fromState, toState, and label");
                }
                WorkflowTransition transition = new WorkflowTransition();
                transition.setTenantId(tenantId);
                transition.setWorkflowId(workflowId);
                transition.setFromState(normalizeKey(source.getFromState()));
                transition.setToState(normalizeKey(source.getToState()));
                transition.setLabel(source.getLabel().trim());
                transition.setActionKey(blankToNull(source.getActionKey()));
                transition.setTemplateKey(blankToNull(source.getTemplateKey()));
                transition.setStampKey(blankToNull(source.getStampKey()));
                transition.setActionRole(blankToNull(source.getActionRole()));
                transition.setNotifyRoles(blankToNull(source.getNotifyRoles()));
                transition.setInstructions(blankToNull(source.getInstructions()));
                transition.setSignatureRules(blankToNull(source.getSignatureRules()));
                transition = transitionRepository.save(transition);
                if (source.getRequiredDocuments() != null) {
                    for (WorkflowDocumentRequirementDto document : source.getRequiredDocuments()) {
                        if (document.getDocumentCategory() == null || document.getDocumentCategory().isBlank()) {
                            throw new IllegalArgumentException("Required documents need a category");
                        }
                        WorkflowDocumentRequirement requirement = new WorkflowDocumentRequirement();
                        requirement.setTenantId(tenantId);
                        requirement.setTransitionId(transition.getId());
                        requirement.setDocumentCategory(normalizeKey(document.getDocumentCategory()));
                        requirement.setTemplateKey(blankToNull(document.getTemplateKey()));
                        documentRequirementRepository.save(requirement);
                    }
                }
            }
        }
    }

    @Transactional(readOnly = true)
    public WorkflowTransitionValidationResponse validateTransition(Long tenantId,
                                                                     WorkflowTransitionValidationRequest request) {
        if (request.getEntityType() == null || request.getEntityId() == null) {
            throw new IllegalArgumentException("entityType and entityId are required");
        }
        ApprovalWorkflowDefinition definition = getActiveDefinition(tenantId, normalizeKey(request.getEntityType()));
        WorkflowTransition transition = transitionRepository.findByWorkflowIdAndFromStateAndToState(
                definition.getId(), normalizeKey(request.getFromState()), normalizeKey(request.getToState()))
            .orElseThrow(() -> new IllegalArgumentException("This state transition is not configured"));
        Set<String> uploaded = attachmentRepository
            .findByTenantIdAndEntityTypeAndEntityIdOrderByUploadedAtDesc(tenantId, normalizeKey(request.getEntityType()), request.getEntityId())
            .stream().map(a -> a.getDocumentCategory())
            .filter(category -> category != null && !category.isBlank())
            .map(this::normalizeKey).collect(Collectors.toSet());
        List<String> missing = documentRequirementRepository.findByTransitionId(transition.getId()).stream()
            .map(WorkflowDocumentRequirement::getDocumentCategory)
            .filter(category -> !uploaded.contains(normalizeKey(category)))
            .toList();
        return WorkflowTransitionValidationResponse.builder()
            .allowed(missing.isEmpty()).transitionLabel(transition.getLabel())
            .missingDocumentCategories(missing).build();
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
            .states(stateRepository.findByWorkflowIdOrderByDisplayOrderAsc(def.getId()).stream().map(this::toDto).toList())
            .transitions(transitionRepository.findByWorkflowIdOrderByIdAsc(def.getId()).stream().map(this::toDto).toList())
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

    private WorkflowStateDto toDto(WorkflowState state) {
        WorkflowStateDto dto = new WorkflowStateDto();
        dto.setStateKey(state.getStateKey()); dto.setLabel(state.getLabel()); dto.setDisplayOrder(state.getDisplayOrder());
        dto.setInitialState(state.isInitialState()); dto.setTerminalState(state.isTerminalState());
        return dto;
    }

    private WorkflowTransitionDto toDto(WorkflowTransition transition) {
        WorkflowTransitionDto dto = new WorkflowTransitionDto();
        dto.setId(transition.getId());
        dto.setFromState(transition.getFromState()); dto.setToState(transition.getToState());
        dto.setLabel(transition.getLabel()); dto.setActionKey(transition.getActionKey());
        dto.setTemplateKey(transition.getTemplateKey()); dto.setStampKey(transition.getStampKey());
        dto.setActionRole(transition.getActionRole()); dto.setNotifyRoles(transition.getNotifyRoles());
        dto.setInstructions(transition.getInstructions());
        dto.setSignatureRules(transition.getSignatureRules());
        dto.setRequiredDocuments(documentRequirementRepository.findByTransitionId(transition.getId()).stream().map(requirement -> {
            WorkflowDocumentRequirementDto document = new WorkflowDocumentRequirementDto();
            document.setDocumentCategory(requirement.getDocumentCategory()); document.setTemplateKey(requirement.getTemplateKey());
            return document;
        }).toList());
        return dto;
    }

    private String normalizeKey(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Workflow key is required");
        return value.trim().toUpperCase().replaceAll("\\s+", "_");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
