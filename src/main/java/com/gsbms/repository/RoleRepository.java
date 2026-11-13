package com.gsbms.repository;

import com.gsbms.domain.enums.RoleCode;
import com.gsbms.entity.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Read access to the seven fixed roles. */
@Repository
public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByCode(RoleCode code);

    boolean existsByCode(RoleCode code);

    List<Role> findAllByOrderByCodeAsc();
}