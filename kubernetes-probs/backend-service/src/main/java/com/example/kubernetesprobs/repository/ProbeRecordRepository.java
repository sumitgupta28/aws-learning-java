package com.example.kubernetesprobs.repository;

import com.example.kubernetesprobs.model.ProbeRecord;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides persistence access to records created by the Flyway migration.
 */
public interface ProbeRecordRepository extends JpaRepository<ProbeRecord, Long> {
}
