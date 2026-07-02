package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PickWaveLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PickWaveLineRepository extends JpaRepository<PickWaveLine, Long> {
    List<PickWaveLine> findByWaveId(Long waveId);
}
