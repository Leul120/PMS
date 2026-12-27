package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.PunchoutCatalogItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PunchoutCatalogItemRepository extends JpaRepository<PunchoutCatalogItem, Long> {
    List<PunchoutCatalogItem> findBySessionIdOrderByNameAsc(Long sessionId);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM PunchoutCatalogItem c WHERE c.sessionId = :sessionId")
    int deleteBySessionId(@Param("sessionId") Long sessionId);
}
