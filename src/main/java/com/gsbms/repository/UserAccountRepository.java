package com.gsbms.repository;

import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.UserStatus;
import com.gsbms.entity.UserAccount;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Login identities and their role assignments. */
@Repository
public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByUsernameIgnoreCase(String username);

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    /**
     * Loads an account together with its roles in a single query. Authentication
     * needs the role set, so this variant avoids a lazy-loading round trip.
     */
    @Query("""
            select distinct u from UserAccount u
            left join fetch u.roles
            where lower(u.username) = lower(:username)
            """)
    Optional<UserAccount> findWithRolesByUsername(@Param("username") String username);

    long countByStatus(UserStatus status);

    @EntityGraph(attributePaths = "roles")
    @Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> findWithRolesById(@Param("id") Long id);

    @EntityGraph(attributePaths = "roles")
    Page<UserAccount> findAllByOrderByFullNameAsc(Pageable pageable);

    @EntityGraph(attributePaths = "roles")
    @Query("""
            select distinct u from UserAccount u
            join u.roles r
            where r.code = :role
              and (:status is null or u.status = :status)
            order by u.fullName asc
            """)
    List<UserAccount> findByRole(@Param("role") RoleCode role, @Param("status") UserStatus status);

    /**
     * Administrator directory search. An empty search string disables text
     * filtering; role and status filters are optional. Roles are loaded lazily
     * inside the service transaction because a fetch join combined with paging
     * would force Hibernate to paginate in memory.
     */
    @Query("""
            select u from UserAccount u
            where (:search = ''
                   or lower(u.username) like lower(concat('%', :search, '%'))
                   or lower(u.fullName) like lower(concat('%', :search, '%'))
                   or lower(u.email) like lower(concat('%', :search, '%')))
              and (:status is null or u.status = :status)
              and (:role is null or exists (select 1 from u.roles r where r.code = :role))
            order by u.fullName asc, u.username asc
            """)
    Page<UserAccount> search(@Param("search") String search,
                             @Param("status") UserStatus status,
                             @Param("role") RoleCode role,
                             Pageable pageable);

    @Query("""
            select count(distinct u) from UserAccount u
            join u.roles r
            where r.code = :role and u.status = :status
            """)
    long countByRoleAndStatus(@Param("role") RoleCode role, @Param("status") UserStatus status);
}