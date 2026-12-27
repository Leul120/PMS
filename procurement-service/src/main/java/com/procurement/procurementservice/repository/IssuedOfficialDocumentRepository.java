package com.procurement.procurementservice.repository;
import com.procurement.procurementservice.entity.IssuedOfficialDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface IssuedOfficialDocumentRepository extends JpaRepository<IssuedOfficialDocument,Long> { Optional<IssuedOfficialDocument> findByIdAndTenantId(Long id,Long tenantId); long countByTenantId(Long tenantId); }
