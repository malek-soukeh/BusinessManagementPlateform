package com.businessmanagementplateform.backend.repository;

import com.businessmanagementplateform.backend.entity.CompanySettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanySettingsRepository extends JpaRepository<CompanySettings, Short> {
}
