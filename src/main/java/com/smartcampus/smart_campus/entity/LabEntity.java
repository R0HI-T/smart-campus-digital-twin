package com.smartcampus.smart_campus.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("LAB")
public class LabEntity extends RoomEntity {

    private String labName;
    private int capacityOfStudents;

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

}
