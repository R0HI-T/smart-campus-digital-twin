package com.smartcampus.smart_campus.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
public class CampusEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String campusName;
    private String location;
    private int studentCapacity;
    private int collegeCode;

    @OneToMany(mappedBy = "campus", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<BuildingEntity> buildings = new ArrayList<>();

    public CampusEntity() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCampusName() {
        return campusName;
    }

    public void setCampusName(String campusName) {
        this.campusName = campusName;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public int getStudentCapacity() {
        return studentCapacity;
    }

    public void setStudentCapacity(int studentCapacity) {
        this.studentCapacity = studentCapacity;
    }

    public int getCollegeCode() {
        return collegeCode;
    }

    public void setCollegeCode(int collegeCode) {
        this.collegeCode = collegeCode;
    }

    public List<BuildingEntity> getBuildings() {
        return Collections.unmodifiableList(buildings);
    }

    public void setBuildings(List<BuildingEntity> buildings) {
        List<BuildingEntity> replacements =
                buildings == null ? List.of() : new ArrayList<>(buildings);
        for (BuildingEntity current : new ArrayList<>(this.buildings)) {
            if (!replacements.contains(current)) {
                current.setCampus(null);
            }
        }
        this.buildings.clear();
        replacements.forEach(building -> building.setCampus(this));
    }

    public void addBuilding(BuildingEntity building) {
        building.setCampus(this);
    }

    public void removeBuilding(BuildingEntity building) {
        building.setCampus(null);
    }

    void addBuildingReference(BuildingEntity building) {
        if (!buildings.contains(building)) {
            buildings.add(building);
        }
    }

    void removeBuildingReference(BuildingEntity building) {
        buildings.remove(building);
    }
}
