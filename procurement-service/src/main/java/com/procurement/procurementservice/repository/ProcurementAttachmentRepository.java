package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ProcurementAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProcurementAttachmentRepository extends JpaRepository<ProcurementAttachment, Long> {
    List<ProcurementAttachment> findByTenantIdAndEntityTypeAndEntityIdOrderByUploadedAtDesc(
        Long tenantId, String entityType, Long entityId);
}
