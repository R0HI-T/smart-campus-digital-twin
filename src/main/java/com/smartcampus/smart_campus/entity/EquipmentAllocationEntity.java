package com.smartcampus.smart_campus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import org.hibernate.annotations.Check;

@Entity
@Table(
        name = "equipment_allocation",
        indexes = {
                @Index(
                        name = "idx_allocation_equipment_history",
                        columnList = "equipment_id, allocated_at"),
                @Index(
                        name = "idx_allocation_lab_status",
                        columnList = "lab_id, allocation_status")
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_allocation_one_active_equipment",
                columnNames = "active_equipment_id"))
@Check(
        name = "ck_allocation_status_timestamps",
        constraints = "(allocation_status = 'ACTIVE' AND closed_at IS NULL) "
                + "OR (allocation_status IN ('RETURNED', 'TRANSFERRED') "
                + "AND closed_at IS NOT NULL)")
public class EquipmentAllocationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "equipment_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_allocation_equipment"))
    private EquipmentEntity equipment;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "lab_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_allocation_lab"))
    private LabEntity lab;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "allocation_status", nullable = false, length = 16)
    private EquipmentAllocationStatus status;

    @NotNull
    @Column(name = "allocated_at", nullable = false)
    private Instant allocatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "allocation_source", nullable = false, length = 24)
    private EquipmentAllocationSource source;

    @Column(
            name = "active_equipment_id",
            columnDefinition = "BIGINT GENERATED ALWAYS AS "
                    + "(CASE WHEN allocation_status = 'ACTIVE' "
                    + "THEN equipment_id ELSE NULL END) STORED",
            insertable = false,
            updatable = false)
    private Long activeEquipmentId;

    public EquipmentAllocationEntity() {
    }

    public Long getId() {
        return id;
    }

    public EquipmentEntity getEquipment() {
        return equipment;
    }

    public void setEquipment(EquipmentEntity equipment) {
        this.equipment = equipment;
    }

    public LabEntity getLab() {
        return lab;
    }

    public void setLab(LabEntity lab) {
        this.lab = lab;
    }

    public EquipmentAllocationStatus getStatus() {
        return status;
    }

    public void setStatus(EquipmentAllocationStatus status) {
        this.status = status;
    }

    public Instant getAllocatedAt() {
        return allocatedAt;
    }

    public void setAllocatedAt(Instant allocatedAt) {
        this.allocatedAt = allocatedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(Instant closedAt) {
        this.closedAt = closedAt;
    }

    public EquipmentAllocationSource getSource() {
        return source;
    }

    public void setSource(EquipmentAllocationSource source) {
        this.source = source;
    }

    public Long getActiveEquipmentId() {
        return activeEquipmentId;
    }
}
