package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.CashHandover;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashHandoverRepository extends JpaRepository<CashHandover, Long> {

    Page<CashHandover> findAllByOrderByHandedAtDescIdDesc(Pageable pageable);
}
