package com.smartcampus.smart_campus.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.validation.constraints.NotNull;

@Entity
public class ComputerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int computerNO;
    private int ram;
    private int storage;
    private String processor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lab_id", nullable = false)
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
