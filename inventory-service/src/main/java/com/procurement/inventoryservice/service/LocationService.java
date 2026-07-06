package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.LocationRequest;
import com.procurement.inventoryservice.dto.LocationResponse;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class LocationService {

    private final LocationRepository locationRepository;

    @Transactional
    public Location ensureDefaultWarehouse(Long tenantId) {
        return locationRepository.findByTenantIdAndCode(tenantId, "MAIN").orElseGet(() -> {
            Location loc = new Location();
            loc.setTenantId(tenantId);
            loc.setCode("MAIN");
            loc.setName("Main Warehouse");
            loc.setType("WAREHOUSE");
            loc.setActive(true);
            loc.setTimezone("UTC");
            log.info("Created default MAIN warehouse for tenant {}", tenantId);
            return locationRepository.save(loc);
        });
    }

    @Transactional
    public Location ensureStaging(Long tenantId) {
        Location main = ensureDefaultWarehouse(tenantId);
        return locationRepository.findByTenantIdAndCode(tenantId, "STAGING").orElseGet(() -> {
            Location loc = new Location();
            loc.setTenantId(tenantId);
            loc.setCode("STAGING");
            loc.setName("Receiving / Staging");
            loc.setType("ZONE");
            loc.setParentLocationId(main.getId());
            loc.setActive(true);
            loc.setTimezone("UTC");
            log.info("Created STAGING zone for tenant {}", tenantId);
            return locationRepository.save(loc);
        });
    }

    @Transactional(readOnly = true)
    public List<LocationResponse> listLocations(Boolean activeOnly) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<Location> locations = Boolean.TRUE.equals(activeOnly)
            ? locationRepository.findByTenantIdAndActive(tenantId, true)
            : locationRepository.findByTenantId(tenantId);
        return locations.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public LocationResponse getById(Long id) {
        return toResponse(findOwned(id));
    }

    @Transactional
    public LocationResponse create(LocationRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (locationRepository.findByTenantIdAndCode(tenantId, request.getCode().trim()).isPresent()) {
            throw new RuntimeException("Location code already exists: " + request.getCode());
        }
        Location loc = new Location();
        loc.setTenantId(tenantId);
        apply(loc, request);
        return toResponse(locationRepository.save(loc));
    }

    @Transactional
    public LocationResponse update(Long id, LocationRequest request) {
        Location loc = findOwned(id);
        apply(loc, request);
        return toResponse(locationRepository.save(loc));
    }

    @Transactional
    public void deactivate(Long id) {
        Location loc = findOwned(id);
        loc.setActive(false);
        locationRepository.save(loc);
    }

    private Location findOwned(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        Location loc = locationRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Location not found: " + id));
        if (!tenantId.equals(loc.getTenantId())) {
            throw new RuntimeException("Location not found: " + id);
        }
        return loc;
    }

    private void apply(Location loc, LocationRequest request) {
        loc.setCode(request.getCode().trim());
        loc.setName(request.getName().trim());
        loc.setType(request.getType() != null ? request.getType().trim().toUpperCase() : "WAREHOUSE");
        loc.setParentLocationId(request.getParentLocationId());
        loc.setPickSequence(request.getPickSequence());
        loc.setAisle(request.getAisle());
        loc.setBay(request.getBay());
        loc.setAddress(request.getAddress());
        loc.setTimezone(request.getTimezone());
        if (request.getActive() != null) loc.setActive(request.getActive());
    }

    private LocationResponse toResponse(Location loc) {
        return LocationResponse.builder()
            .id(loc.getId())
            .tenantId(loc.getTenantId())
            .code(loc.getCode())
            .name(loc.getName())
            .type(loc.getType())
            .parentLocationId(loc.getParentLocationId())
            .pickSequence(loc.getPickSequence())
            .aisle(loc.getAisle())
            .bay(loc.getBay())
            .address(loc.getAddress())
            .timezone(loc.getTimezone())
            .active(loc.isActive())
            .createdAt(loc.getCreatedAt())
            .updatedAt(loc.getUpdatedAt())
            .build();
    }
}
