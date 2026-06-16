package com.procurement.authservice.repository;

import com.procurement.authservice.domain.RoleFamily;
import com.procurement.authservice.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByRoleName(String roleName);

    boolean existsByRoleNameIgnoreCase(String roleName);

    List<Role> findByRoleFamilyOrderByRoleNameAsc(RoleFamily roleFamily);

    @Query("SELECT COALESCE(MAX(r.roleId), 0) FROM Role r")
    Long findMaxRoleId();
}
