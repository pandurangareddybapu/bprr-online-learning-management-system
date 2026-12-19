package com.bprr.lms.identity.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByExternalId(String externalId);

    @Query("""
            select u from User u
            where (:q is null or lower(u.email) like lower(concat('%', cast(:q as string), '%'))
                   or lower(u.displayName) like lower(concat('%', cast(:q as string), '%')))
              and (:status is null or u.status = :status)
            """)
    Page<User> search(@Param("q") String q, @Param("status") User.Status status, Pageable pageable);

    @Query(value = "select distinct permission_code from role_permissions where role_code in (:roles)", nativeQuery = true)
    Set<String> permissionsFor(@Param("roles") Collection<String> roles);

    @Query(value = "select count(*) from roles where code = :code", nativeQuery = true)
    int roleExists(@Param("code") String code);

    List<User> findByIdIn(Collection<UUID> ids);
}
