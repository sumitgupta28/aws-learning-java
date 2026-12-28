package com.example.kubernetesprobs.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * Minimal persisted record used to verify Flyway and JPA against PostgreSQL.
 */
@Entity
@Table(name = "probe_records")
public class ProbeRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private OffsetDateTime createdAt;

    protected ProbeRecord() {
    }

    /**
     * Creates a probe record value.
     *
     * @param name descriptive record name
     */
    public ProbeRecord(final String name) {
        this.name = name;
    }

    /**
     * Returns the database-generated identifier.
     *
     * @return record identifier
     */
    public Long getId() {
        return id;
    }

    /**
     * Returns the record name.
     *
     * @return record name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the database creation timestamp.
     *
     * @return creation timestamp
     */
    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
