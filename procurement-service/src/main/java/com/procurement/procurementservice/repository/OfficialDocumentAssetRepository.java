package com.procurement.procurementservice.repository;
import com.procurement.procurementservice.entity.OfficialDocumentAsset;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface OfficialDocumentAssetRepository extends JpaRepository<OfficialDocumentAsset, Long> {
 List<OfficialDocumentAsset> findByTenantIdAndAssetTypeOrderByAssetKeyAscVersionDesc(Long tenantId, String assetType);
 Optional<OfficialDocumentAsset> findByIdAndTenantId(Long id, Long tenantId);
}
