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
public class FloorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int floorNo;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "building_id", nullable = false)
    private BuildingEntity building;

    @OneToMany(mappedBy = "floor", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<RoomEntity> rooms = new ArrayList<>();

    public FloorEntity() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public int getFloorNo() {
        return floorNo;
    }

    public void setFloorNo(int floorNo) {
        this.floorNo = floorNo;
    }

    public BuildingEntity getBuilding() {
        return building;
    }

    public void setBuilding(BuildingEntity building) {
        if (this.building == building) {
            if (building != null) {
                building.addFloorReference(this);
            }
            return;
        }
        BuildingEntity previous = this.building;
        this.building = building;
        if (previous != null) {
            previous.removeFloorReference(this);
        }
        if (building != null) {
            building.addFloorReference(this);
        }
    }

    public List<RoomEntity> getRooms() {
        return Collections.unmodifiableList(rooms);
    }

    public void setRooms(List<RoomEntity> rooms) {
        List<RoomEntity> replacements = rooms == null ? List.of() : new ArrayList<>(rooms);
        for (RoomEntity current : new ArrayList<>(this.rooms)) {
            if (!replacements.contains(current)) {
                current.setFloor(null);
            }
        }
        this.rooms.clear();
        replacements.forEach(room -> room.setFloor(this));
    }

    public void addRoom(RoomEntity room) {
        room.setFloor(this);
    }

    public void removeRoom(RoomEntity room) {
        room.setFloor(null);
    }

    void addRoomReference(RoomEntity room) {
        if (!rooms.contains(room)) {
            rooms.add(room);
        }
    }

    void removeRoomReference(RoomEntity room) {
        rooms.remove(room);
    }
}
