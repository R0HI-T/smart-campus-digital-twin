package com.smartcampus.smart_campus.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
public class BuildingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String buildingName;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campus_id", nullable = false)
    private CampusEntity campus;

    @OneToMany(mappedBy = "building", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<FloorEntity> floors = new ArrayList<>();

    public BuildingEntity() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBuildingName() {
        return buildingName;
    }

    public void setBuildingName(String buildingName) {
        this.buildingName = buildingName;
    }

    public CampusEntity getCampus() {
        return campus;
    }

    public void setCampus(CampusEntity campus) {
        if (this.campus == campus) {
            if (campus != null) {
                campus.addBuildingReference(this);
            }
            return;
        }
        CampusEntity previous = this.campus;
        this.campus = campus;
        if (previous != null) {
            previous.removeBuildingReference(this);
        }
        if (campus != null) {
            campus.addBuildingReference(this);
        }
    }

    public List<FloorEntity> getFloors() {
        return Collections.unmodifiableList(floors);
    }

    public void setFloors(List<FloorEntity> floors) {
        List<FloorEntity> replacements = floors == null ? List.of() : new ArrayList<>(floors);
        for (FloorEntity current : new ArrayList<>(this.floors)) {
            if (!replacements.contains(current)) {
                current.setBuilding(null);
            }
        }
        this.floors.clear();
        replacements.forEach(floor -> floor.setBuilding(this));
    }

    public void addFloor(FloorEntity floor) {
        floor.setBuilding(this);
    }

    public void removeFloor(FloorEntity floor) {
        floor.setBuilding(null);
    }

    void addFloorReference(FloorEntity floor) {
        if (!floors.contains(floor)) {
            floors.add(floor);
        }
    }

    void removeFloorReference(FloorEntity floor) {
        floors.remove(floor);
    }
}
