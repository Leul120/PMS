package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.PunchoutCartLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PunchoutCartLineRepository extends JpaRepository<PunchoutCartLine, Long> {
    List<PunchoutCartLine> findBySessionIdOrderByIdAsc(Long sessionId);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM PunchoutCartLine c WHERE c.sessionId = :sessionId")
    int deleteBySessionId(@Param("sessionId") Long sessionId);
}
