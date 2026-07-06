package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.ReasonCodeRequest;
import com.procurement.inventoryservice.entity.ReasonCode;
import com.procurement.inventoryservice.repository.ReasonCodeRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReasonCodeService {

    private final ReasonCodeRepository repository;

    @Transactional(readOnly = true)
    public List<ReasonCode> list() {
        return repository.findByTenantId(TenantContext.requireCurrentTenant());
    }

    @Transactional
    public ReasonCode create(ReasonCodeRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (repository.findByTenantIdAndCode(tenantId, request.getCode().trim().toUpperCase()).isPresent()) {
            throw new RuntimeException("Reason code already exists: " + request.getCode());
        }
        ReasonCode code = new ReasonCode();
        code.setTenantId(tenantId);
        code.setCode(request.getCode().trim().toUpperCase());
        code.setLabel(request.getLabel() != null ? request.getLabel() : request.getCode());
        code.setMovementTypes(request.getMovementTypes());
        code.setRequiresApproval(request.isRequiresApproval());
        code.setActive(request.getActive() == null || request.getActive());
        return repository.save(code);
    }

    @Transactional
    public void delete(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        ReasonCode code = repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Reason code not found: " + id));
        if (!tenantId.equals(code.getTenantId())) {
            throw new RuntimeException("Reason code not found: " + id);
        }
        repository.delete(code);
    }
}
