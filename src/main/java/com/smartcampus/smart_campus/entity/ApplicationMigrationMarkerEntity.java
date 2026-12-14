package com.smartcampus.smart_campus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

@Entity
@Table(name = "application_migration_marker")
public class ApplicationMigrationMarkerEntity {

    @Id
    @Column(name = "migration_key", length = 100)
    private String migrationKey;

    @NotNull
    @Column(name = "applied_at", nullable = false)
    private Instant appliedAt;

    protected ApplicationMigrationMarkerEntity() {
    }

    public ApplicationMigrationMarkerEntity(String migrationKey, Instant appliedAt) {
        this.migrationKey = migrationKey;
        this.appliedAt = appliedAt;
    }

    public String getMigrationKey() {
        return migrationKey;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }
}
