package com.smartcampus.smart_campus.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@DiscriminatorValue("LAB")
public class LabEntity extends RoomEntity {

    private String labName;
    private int capacityOfStudents;

    @OneToMany(mappedBy = "lab", cascade = {CascadeType.PERSIST, CascadeType.REMOVE})
    @OrderBy("id ASC")
    private List<ComputerEntity> computers = new ArrayList<>();

    public LabEntity() {
    }

    public String getLabName() {
        return labName;
    }

    public void setLabName(String labName) {
        this.labName = labName;
    }

    public int getCapacityOfStudents() {
        return capacityOfStudents;
    }

    public void setCapacityOfStudents(int capacityOfStudents) {
        this.capacityOfStudents = capacityOfStudents;
    }

    public List<ComputerEntity> getComputers() {
        return Collections.unmodifiableList(computers);
    }

    public void setComputers(List<ComputerEntity> computers) {
        List<ComputerEntity> replacements =
                computers == null ? List.of() : new ArrayList<>(computers);
        for (ComputerEntity current : new ArrayList<>(this.computers)) {
            if (!replacements.contains(current)) {
                current.setLab(null);
            }
        }
        this.computers.clear();
        replacements.forEach(computer -> computer.setLab(this));
    }

    public void addComputer(ComputerEntity computer) {
        computer.setLab(this);
    }

    public void removeComputer(ComputerEntity computer) {
        computer.setLab(null);
    }

    void addComputerReference(ComputerEntity computer) {
        if (!computers.contains(computer)) {
            computers.add(computer);
        }
    }

    void removeComputerReference(ComputerEntity computer) {
        computers.remove(computer);
    }
}
