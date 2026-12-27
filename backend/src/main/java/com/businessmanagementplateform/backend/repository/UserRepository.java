package com.businessmanagementplateform.backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findByRoleNameAndStatusOrderByFirstNameAscLastNameAsc(RoleType role, UserStatus status);

    boolean existsByEmailAndIdNot(String email, Long id);

    /** The active managers and administrators who chose a PIN: they can agree to cancel a sale (D54). */
    List<User> findByStatusAndRoleNameInAndPosPinHashIsNotNullOrderByFirstNameAscLastNameAsc(
            UserStatus status, Collection<RoleType> roles);

    /** Every user with the role, active or not. */
    List<User> findByRoleNameOrderByFirstNameAscLastNameAsc(RoleType role);

    /** Locks the user: two handovers of the same courier wait for each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}