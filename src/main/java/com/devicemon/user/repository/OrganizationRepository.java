package com.devicemon.user.repository;

import com.devicemon.user.entity.Organization;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    boolean existsByNameIgnoreCase(String name);

    @Query("""
            SELECT o FROM Organization o
             WHERE (:status IS NULL OR o.status = :status)
               AND (:q IS NULL OR LOWER(o.name) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Organization> search(@Param("status") Organization.Status status, @Param("q") String q, Pageable pageable);
}
