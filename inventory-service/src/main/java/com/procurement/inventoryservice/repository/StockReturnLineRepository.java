package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockReturnLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockReturnLineRepository extends JpaRepository<StockReturnLine, Long> {
    List<StockReturnLine> findByReturnId(Long returnId);
}
