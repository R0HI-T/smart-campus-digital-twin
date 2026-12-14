package com.smartcampus.smart_campus.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;

@Entity
public class ComputerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int computerNO;
    private int ram;
    private int storage;
    private String processor;

    @Enumerated(EnumType.STRING)
    @Column(name = "ram_unit", length = 8)
    private DataSizeUnit ramUnit;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_unit", length = 8)
    private DataSizeUnit storageUnit;

    @OneToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "equipment_id", unique = true, nullable = true)
    private EquipmentEntity equipment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lab_id")
    private LabEntity lab;

    public ComputerEntity() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public int getComputerNO() {
        return computerNO;
    }

    public void setComputerNO(int computerNO) {
        this.computerNO = computerNO;
    }

    public int getRam() {
        return ram;
    }

    public void setRam(int ram) {
        this.ram = ram;
    }

    public int getStorage() {
        return storage;
    }

    public void setStorage(int storage) {
        this.storage = storage;
    }

    public String getProcessor() {
        return processor;
    }

    public void setProcessor(String processor) {
        this.processor = processor;
    }

    public DataSizeUnit getRamUnit() {
        return ramUnit;
    }

    public void setRamUnit(DataSizeUnit ramUnit) {
        this.ramUnit = ramUnit;
    }

    public DataSizeUnit getStorageUnit() {
        return storageUnit;
    }

    public void setStorageUnit(DataSizeUnit storageUnit) {
        this.storageUnit = storageUnit;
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
        if (this.lab == lab) {
            if (lab != null) {
                lab.addComputerReference(this);
            }
            return;
        }
        LabEntity previous = this.lab;
        this.lab = lab;
        if (previous != null) {
            previous.removeComputerReference(this);
        }
        if (lab != null) {
            lab.addComputerReference(this);
        }
    }
}
