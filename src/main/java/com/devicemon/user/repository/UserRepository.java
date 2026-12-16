package com.devicemon.user.repository;

import com.devicemon.events.UserRole;
import com.devicemon.user.enums.ActivityStatus;
import com.devicemon.user.entity.User;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByEmailIgnoreCase(String email);

    /** For CUSTOMER users companyName is the organization's name; keep it in sync on rename. */
    @Modifying
    @Query("UPDATE User u SET u.companyName = :name WHERE u.customerOrgId = :orgId")
    int renameCompany(@Param("orgId") UUID orgId, @Param("name") String name);

    @Query("""
            SELECT u FROM User u
             WHERE (:role IS NULL OR u.role = :role)
               AND (:customerOrgId IS NULL OR u.customerOrgId = :customerOrgId)
               AND (:status IS NULL OR u.activityStatus = :status)
               AND (:q IS NULL OR LOWER(u.name) LIKE LOWER(CONCAT('%', :q, '%'))
                               OR LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
                               OR LOWER(u.companyName) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<User> search(@Param("role") UserRole role,
                      @Param("customerOrgId") UUID customerOrgId,
                      @Param("status") ActivityStatus status,
                      @Param("q") String q,
                      Pageable pageable);
}
