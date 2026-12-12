package com.smartcampus.smart_campus.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("CLASSROOM")
public class ClassroomEntity extends RoomEntity {

    private int capacityOfStudents;
    private String className;
    private String teachingBoard;
    private boolean projector;

    public ClassroomEntity() {
    }

    public int getCapacityOfStudents() {
        return capacityOfStudents;
    }

    public void setCapacityOfStudents(int capacityOfStudents) {
        this.capacityOfStudents = capacityOfStudents;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getTeachingBoard() {
        return teachingBoard;
    }

    public void setTeachingBoard(String teachingBoard) {
        this.teachingBoard = teachingBoard;
    }

    public boolean isProjector() {
        return projector;
    }

    public void setProjector(boolean projector) {
        this.projector = projector;
    }
}
