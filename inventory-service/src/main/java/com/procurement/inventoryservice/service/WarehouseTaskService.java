package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.domain.WarehouseTaskStatus;
import com.procurement.inventoryservice.domain.WarehouseTaskType;
import com.procurement.inventoryservice.dto.WarehouseTaskRequest;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.PickWaveLine;
import com.procurement.inventoryservice.entity.WarehouseTask;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.PickWaveLineRepository;
import com.procurement.inventoryservice.repository.WarehouseTaskRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WarehouseTaskService {

    private final WarehouseTaskRepository taskRepository;
    private final InventoryRepository inventoryRepository;
    private final PickWaveLineRepository waveLineRepository;

    @Transactional(readOnly = true)
    public List<WarehouseTask> list(String status, Long assignedTo) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (assignedTo != null) {
            return taskRepository.findByTenantIdAndAssignedToOrderByPriorityDescCreatedAtAsc(tenantId, assignedTo);
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            return taskRepository.findByTenantIdAndStatusOrderByPriorityDescCreatedAtAsc(
                tenantId, status.trim().toUpperCase(Locale.ROOT));
        }
        return taskRepository.findByTenantIdOrderByPriorityDescCreatedAtAsc(tenantId);
    }

    @Transactional
    public WarehouseTask create(WarehouseTaskRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String type = request.getType().trim().toUpperCase(Locale.ROOT);
        try {
            WarehouseTaskType.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new InventoryException("Invalid task type: " + request.getType());
        }

        WarehouseTask task = new WarehouseTask();
        task.setTenantId(tenantId);
        task.setTaskNumber("TSK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT));
        task.setType(type);
        task.setStatus(WarehouseTaskStatus.OPEN.name());
        task.setPriority(request.getPriority() != null ? request.getPriority() : 0);
        task.setLocationId(request.getLocationId());
        task.setToLocationId(request.getToLocationId());
        task.setReferenceType(request.getReferenceType());
        task.setReferenceId(request.getReferenceId());
        task.setNotes(request.getNotes());
        task.setCreatedBy(userId);

        if (request.getItemCode() != null && !request.getItemCode().isBlank()) {
            InventoryItem item = inventoryRepository
                .findByTenantIdAndItemCode(tenantId, request.getItemCode().trim())
                .orElseThrow(() -> new InventoryException("Item not found: " + request.getItemCode()));
            task.setItemId(item.getId());
            task.setItemCode(item.getItemCode());
        } else if (request.getItemId() != null) {
            InventoryItem item = inventoryRepository.findById(request.getItemId())
                .orElseThrow(() -> new InventoryException("Item not found: " + request.getItemId()));
            task.setItemId(item.getId());
            task.setItemCode(item.getItemCode());
        }
        task.setQuantity(request.getQuantity());

        if (request.getAssignedTo() != null) {
            task.setAssignedTo(request.getAssignedTo());
            task.setStatus(WarehouseTaskStatus.ASSIGNED.name());
        }
        return taskRepository.save(task);
    }

    @Transactional
    public List<WarehouseTask> createPickTasksFromWave(Long waveId, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<PickWaveLine> lines = waveLineRepository.findByWaveId(waveId);
        List<WarehouseTask> created = new java.util.ArrayList<>();
        for (PickWaveLine line : lines) {
            if (line.isPicked()) continue;
            WarehouseTaskRequest req = new WarehouseTaskRequest();
            req.setType(WarehouseTaskType.PICK.name());
            req.setPriority(10);
            req.setLocationId(line.getLocationId());
            req.setReferenceType(ReferenceType.WAVE.name());
            req.setReferenceId(waveId);
            req.setItemId(line.getItemId());
            req.setItemCode(line.getItemCode());
            req.setQuantity(line.getQuantity());
            req.setNotes("Wave pick line #" + line.getId());
            created.add(create(req, userId));
        }
        return created;
    }

    @Transactional
    public WarehouseTask assign(Long taskId, Long userId) {
        WarehouseTask task = requireOwned(taskId);
        if (WarehouseTaskStatus.COMPLETED.name().equals(task.getStatus())
            || WarehouseTaskStatus.CANCELLED.name().equals(task.getStatus())) {
            throw new InventoryException("Cannot assign task in status " + task.getStatus());
        }
        task.setAssignedTo(userId);
        task.setStatus(WarehouseTaskStatus.ASSIGNED.name());
        return taskRepository.save(task);
    }

    @Transactional
    public WarehouseTask start(Long taskId, Long userId) {
        WarehouseTask task = requireOwned(taskId);
        if (task.getAssignedTo() == null) {
            task.setAssignedTo(userId);
        }
        task.setStatus(WarehouseTaskStatus.IN_PROGRESS.name());
        task.setStartedAt(LocalDateTime.now());
        return taskRepository.save(task);
    }

    @Transactional
    public WarehouseTask complete(Long taskId) {
        WarehouseTask task = requireOwned(taskId);
        task.setStatus(WarehouseTaskStatus.COMPLETED.name());
        task.setCompletedAt(LocalDateTime.now());
        return taskRepository.save(task);
    }

    @Transactional
    public WarehouseTask cancel(Long taskId) {
        WarehouseTask task = requireOwned(taskId);
        if (WarehouseTaskStatus.COMPLETED.name().equals(task.getStatus())) {
            throw new InventoryException("Cannot cancel a completed task");
        }
        task.setStatus(WarehouseTaskStatus.CANCELLED.name());
        return taskRepository.save(task);
    }

    private WarehouseTask requireOwned(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return taskRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new InventoryException("Task not found: " + id));
    }
}
