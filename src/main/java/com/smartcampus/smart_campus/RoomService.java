package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.dto.ClassroomRequest;
import com.smartcampus.smart_campus.entity.BuildingEntity;
import com.smartcampus.smart_campus.entity.CampusEntity;
import com.smartcampus.smart_campus.entity.CampusRepository;
import com.smartcampus.smart_campus.entity.ClassroomEntity;
import com.smartcampus.smart_campus.entity.FloorEntity;
import com.smartcampus.smart_campus.entity.FloorRepository;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.exception.RoomApiException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomService {

    private final RoomRepository roomRepository;
    private final CampusRepository campusRepository;
    private final FloorRepository floorRepository;

    public RoomService(
            RoomRepository roomRepository,
            CampusRepository campusRepository,
            FloorRepository floorRepository) {
        this.roomRepository = roomRepository;
        this.campusRepository = campusRepository;
        this.floorRepository = floorRepository;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRooms() {
        List<Map<String, Object>> rooms = new ArrayList<>();
        for (RoomEntity room : roomRepository.findAllByOrderByIdAsc()) {
            rooms.add(toResponse(room));
        }
        return rooms;
    }

    @Transactional
    public void createClassroom(ClassroomRequest request) {
        if (roomRepository.existsByRoomNo(request.roomNo())) {
            throw new RoomApiException(
                    RoomApiException.Code.DUPLICATE_ROOM_NUMBER,
                    "Room " + request.roomNo() + " already exists.");
        }

        FloorEntity floor = resolveCreationFloor(request.floorId());
        if (floor.getBuilding() == null || floor.getBuilding().getCampus() == null) {
            throw new RoomApiException(
                    RoomApiException.Code.LOCATION_NOT_FOUND,
                    "The selected floor is not connected to a building and campus.");
        }

        ClassroomEntity classroom = new ClassroomEntity();
        applyRequest(classroom, request);
        classroom.setRoomNo(request.roomNo());
        classroom.setFloor(floor);
        roomRepository.saveAndFlush(classroom);
    }

    @Transactional
    public void updateClassroom(int roomNo, ClassroomRequest request) {
        RoomEntity room = roomRepository.findByRoomNo(roomNo)
                .orElseThrow(() -> new RoomApiException(
                        RoomApiException.Code.ROOM_NOT_FOUND,
                        "Classroom " + roomNo + " was not found."));
        if (!(room instanceof ClassroomEntity classroom)) {
            throw new RoomApiException(
                    RoomApiException.Code.UNSUPPORTED_OPERATION,
                    "Only classrooms can be updated.");
        }
        if (classroom.getRoomNo() != request.roomNo()
                && roomRepository.existsByRoomNoAndIdNot(request.roomNo(), classroom.getId())) {
            throw new RoomApiException(
                    RoomApiException.Code.DUPLICATE_ROOM_NUMBER,
                    "Room " + request.roomNo() + " already exists.");
        }

        applyRequest(classroom, request);
        classroom.setRoomNo(request.roomNo());
        roomRepository.saveAndFlush(classroom);
    }

    @Transactional
    public void deleteRoom(int roomNo) {
        RoomEntity room = roomRepository.findByRoomNo(roomNo)
                .orElseThrow(() -> new RoomApiException(
                        RoomApiException.Code.ROOM_NOT_FOUND,
                        "Room " + roomNo + " was not found."));
        roomRepository.delete(room);
    }

    private Map<String, Object> toResponse(RoomEntity room) {
        FloorEntity floor = room.getFloor();
        BuildingEntity building = floor.getBuilding();
        Map<String, Object> response = new LinkedHashMap<>();

        response.put("roomNo", room.getRoomNo());
        response.put("floorNo", floor.getFloorNo());
        response.put("building", building.getBuildingName());
        response.put("lights", room.getLights());
        response.put("fans", room.getFans());
        response.put("doors", room.getDoor());
        response.put("windows", room.getWindow());
        response.put("cctvs", room.getCctv());

        if (room instanceof ClassroomEntity classroom) {
            response.put("type", "Classroom");
            response.put("capacity", classroom.getCapacityOfStudents());
            response.put("className", classroom.getClassName());
            response.put("teachingBoard", classroom.getTeachingBoard());
            response.put("projector", classroom.isProjector());
        } else if (room instanceof LabEntity lab) {
            response.put("type", "Lab");
            response.put("labName", lab.getLabName());
            response.put("capacity", lab.getCapacityOfStudents());
            response.put("computers", lab.getComputers().size());
        }

        return response;
    }

    private void applyRequest(ClassroomEntity classroom, ClassroomRequest request) {
        classroom.setLights(request.lights());
        classroom.setFans(request.fans());
        classroom.setDoor(request.doors());
        classroom.setWindow(request.windows());
        classroom.setCctv(request.cctvs());
        classroom.setCapacityOfStudents(request.capacity());
        classroom.setClassName(request.className());
        classroom.setTeachingBoard(request.teachingBoard());
        classroom.setProjector(request.projector());
    }

    private <T> T first(List<T> values, String message) {
        if (values == null || values.isEmpty()) {
            throw new RoomApiException(RoomApiException.Code.LOCATION_NOT_FOUND, message);
        }
        return values.get(0);
    }

    private FloorEntity resolveCreationFloor(Long floorId) {
        if (floorId != null) {
            return floorRepository.findById(floorId)
                    .orElseThrow(() -> new RoomApiException(
                            RoomApiException.Code.LOCATION_NOT_FOUND,
                            "Floor " + floorId + " was not found."));
        }

        CampusEntity campus = campusRepository.findByCollegeCode(3)
                .orElseThrow(() -> new RoomApiException(
                        RoomApiException.Code.LOCATION_NOT_FOUND,
                        "The campus for new rooms was not found."));
        BuildingEntity building = first(campus.getBuildings(), "Campus has no buildings");
        return first(building.getFloors(), "Building has no floors");
    }
}
