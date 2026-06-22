package com.procurement.procurementservice.service;

import com.procurement.procurementservice.domain.ContractStatus;
import com.procurement.procurementservice.dto.ContractRequest;
import com.procurement.procurementservice.dto.ContractResponse;
import com.procurement.procurementservice.entity.Contract;
import com.procurement.procurementservice.infrastructure.client.VendorClient;
import com.procurement.procurementservice.infrastructure.lock.DistributedLock;
import com.procurement.procurementservice.repository.ContractRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ContractService {

    private final ContractRepository contractRepository;
    private final VendorClient vendorClient;

    @Transactional(readOnly = true)
    public List<ContractResponse> list(String status) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<Contract> contracts = status != null && !status.isBlank()
            ? contractRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status.trim().toUpperCase())
            : contractRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return contracts.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ContractResponse get(Long id) {
        return toResponse(require(id));
    }

    @Transactional
    public ContractResponse create(ContractRequest request, Long userId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String number = request.getContractNumber() != null && !request.getContractNumber().isBlank()
            ? request.getContractNumber().trim()
            : "CTR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (contractRepository.existsByTenantIdAndContractNumber(tenantId, number)) {
            throw new RuntimeException("Contract number already exists: " + number);
        }

        Contract c = new Contract();
        c.setTenantId(tenantId);
        c.setContractNumber(number);
        c.setVendorId(request.getVendorId());
        c.setTitle(request.getTitle());
        c.setStatus(normalizeStatus(request.getStatus(), ContractStatus.DRAFT));
        c.setStartDate(request.getStartDate());
        c.setEndDate(request.getEndDate());
        c.setTotalValue(request.getTotalValue());
        c.setRemainingValue(request.getTotalValue());
        c.setCurrency(request.getCurrency() != null && !request.getCurrency().isBlank()
            ? request.getCurrency().trim().toUpperCase() : "USD");
        c.setCostCenter(request.getCostCenter());
        c.setGlAccount(request.getGlAccount());
        c.setSourceRfqId(request.getSourceRfqId());
        c.setNotes(request.getNotes());
        c.setCreatedBy(userId);
        c.setCreatedAt(LocalDateTime.now());
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    @Transactional
    public ContractResponse update(Long id, ContractRequest request) {
        Contract c = require(id);
        if (ContractStatus.CANCELLED.equals(c.getStatus())) {
            throw new RuntimeException("Cannot update a cancelled contract");
        }
        c.setTitle(request.getTitle());
        c.setVendorId(request.getVendorId());
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            c.setStatus(normalizeStatus(request.getStatus(), c.getStatus()));
        }
        c.setStartDate(request.getStartDate());
        c.setEndDate(request.getEndDate());
        if (request.getTotalValue() != null) {
            BigDecimal consumed = c.getTotalValue().subtract(c.getRemainingValue());
            if (request.getTotalValue().compareTo(consumed) < 0) {
                throw new RuntimeException("totalValue cannot be less than already released amount (" + consumed + ")");
            }
            c.setTotalValue(request.getTotalValue());
            c.setRemainingValue(request.getTotalValue().subtract(consumed));
        }
        if (request.getCurrency() != null && !request.getCurrency().isBlank()) {
            c.setCurrency(request.getCurrency().trim().toUpperCase());
        }
        c.setCostCenter(request.getCostCenter());
        c.setGlAccount(request.getGlAccount());
        c.setSourceRfqId(request.getSourceRfqId());
        c.setNotes(request.getNotes());
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    @Transactional
    public ContractResponse activate(Long id) {
        Contract c = require(id);
        if (!ContractStatus.DRAFT.equals(c.getStatus()) && !ContractStatus.EXPIRED.equals(c.getStatus())) {
            throw new RuntimeException("Only DRAFT or EXPIRED contracts can be activated");
        }
        c.setStatus(ContractStatus.ACTIVE);
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    @Transactional
    public ContractResponse cancel(Long id) {
        Contract c = require(id);
        c.setStatus(ContractStatus.CANCELLED);
        c.setUpdatedAt(LocalDateTime.now());
        return toResponse(contractRepository.save(c));
    }

    /** Validates and consumes remaining capacity for a release PO. */
    @Transactional
    @DistributedLock(key = "'contract:release:' + #contractId", waitTime = 5, leaseTime = 30)
    public Contract consumeForRelease(Long contractId, Long vendorId, BigDecimal amount) {
        Contract c = require(contractId);
        if (!ContractStatus.ACTIVE.equals(c.getStatus())) {
            throw new RuntimeException("Contract must be ACTIVE to create a release PO (status=" + c.getStatus() + ")");
        }
        LocalDate today = LocalDate.now();
        if (c.getStartDate() != null && today.isBefore(c.getStartDate())) {
            throw new RuntimeException("Contract has not started yet");
        }
        if (c.getEndDate() != null && today.isAfter(c.getEndDate())) {
            c.setStatus(ContractStatus.EXPIRED);
            contractRepository.save(c);
            throw new RuntimeException("Contract has expired");
        }
        if (!c.getVendorId().equals(vendorId)) {
            throw new RuntimeException("PO vendor must match the contract vendor");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Release amount must be positive");
        }
        if (c.getRemainingValue().compareTo(amount) < 0) {
            throw new RuntimeException("Release amount exceeds remaining contract value ("
                + c.getRemainingValue() + " " + c.getCurrency() + ")");
        }
        c.setRemainingValue(c.getRemainingValue().subtract(amount));
        c.setUpdatedAt(LocalDateTime.now());
        return contractRepository.save(c);
    }

    private Contract require(Long id) {
        return contractRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Contract not found"));
    }

    private String normalizeStatus(String status, String fallback) {
        if (status == null || status.isBlank()) return fallback;
        String s = status.trim().toUpperCase();
        return switch (s) {
            case ContractStatus.DRAFT, ContractStatus.ACTIVE,
                 ContractStatus.EXPIRED, ContractStatus.CANCELLED -> s;
            default -> throw new RuntimeException("Invalid contract status: " + status);
        };
    }

    private ContractResponse toResponse(Contract c) {
        String vendorName = null;
        try {
            vendorName = vendorClient.getVendorName(c.getVendorId());
        } catch (Exception e) {
            log.warn("Could not resolve vendor name for contract {}: {}", c.getId(), e.getMessage());
        }
        return ContractResponse.builder()
            .id(c.getId())
            .contractNumber(c.getContractNumber())
            .vendorId(c.getVendorId())
            .vendorName(vendorName)
            .title(c.getTitle())
            .status(c.getStatus())
            .startDate(c.getStartDate())
            .endDate(c.getEndDate())
            .totalValue(c.getTotalValue())
            .remainingValue(c.getRemainingValue())
            .currency(c.getCurrency())
            .costCenter(c.getCostCenter())
            .glAccount(c.getGlAccount())
            .sourceRfqId(c.getSourceRfqId())
            .notes(c.getNotes())
            .createdBy(c.getCreatedBy())
            .createdAt(c.getCreatedAt())
            .updatedAt(c.getUpdatedAt())
            .build();
    }
}
