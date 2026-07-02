package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PackOrderLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PackOrderLineRepository extends JpaRepository<PackOrderLine, Long> {
    List<PackOrderLine> findByPackId(Long packId);
}
