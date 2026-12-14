package com.smartcampus.smart_campus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.smartcampus.smart_campus.dto.AvailableRoomResponse;
import com.smartcampus.smart_campus.dto.ClassroomRequest;
import com.smartcampus.smart_campus.entity.BuildingEntity;
import com.smartcampus.smart_campus.entity.CampusEntity;
import com.smartcampus.smart_campus.entity.CampusRepository;
import com.smartcampus.smart_campus.entity.ClassroomEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.FloorEntity;
import com.smartcampus.smart_campus.entity.FloorRepository;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomBookingRepository;
import com.smartcampus.smart_campus.entity.RoomBookingStatus;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.entity.RoomType;
import com.smartcampus.smart_campus.exception.EquipmentAllocationException;
import com.smartcampus.smart_campus.exception.RoomApiException;
import com.smartcampus.smart_campus.exception.RoomBookingException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomService {

    private final RoomRepository roomRepository;
    private final CampusRepository campusRepository;
    private final FloorRepository floorRepository;
    private final EquipmentAllocationRepository allocationRepository;
    private final ComputerRepository computerRepository;
    private final RoomBookingRepository bookingRepository;

    public RoomService(
            RoomRepository roomRepository,
            CampusRepository campusRepository,
            FloorRepository floorRepository,
            EquipmentAllocationRepository allocationRepository,
            ComputerRepository computerRepository,
            RoomBookingRepository bookingRepository) {
        this.roomRepository = roomRepository;
        this.campusRepository = campusRepository;
        this.floorRepository = floorRepository;
        this.allocationRepository = allocationRepository;
        this.computerRepository = computerRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getRooms() {
        List<Map<String, Object>> rooms = new ArrayList<>();
        for (RoomEntity room : roomRepository.findAllByOrderByIdAsc()) {
            rooms.add(toResponse(room));
        }
        return rooms;
    }

    @Transactional(readOnly = true)
    public List<AvailableRoomResponse> getAvailableRooms(Instant startAt, Instant endAt) {
        if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
            throw new RoomBookingException(
                    RoomBookingException.Code.INVALID_TIME_RANGE,
                    "startAt must be before endAt.");
        }

        return roomRepository.findAvailableRooms(
                        startAt, endAt, RoomBookingStatus.CONFIRMED)
                .stream()
                .map(room -> {
                    FloorEntity floor = room.getFloor();
                    BuildingEntity building = floor.getBuilding();
                    return new AvailableRoomResponse(
                            room.getId(),
                            room.getRoomNo(),
                            room.getRoomType(),
                            floor.getFloorNo(),
                            building.getBuildingName());
                })
                .toList();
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
        classroom.setRoomType(request.roomType() == null ? RoomType.CLASSROOM : request.roomType());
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
        if (request.roomType() != null) {
            classroom.setRoomType(request.roomType());
        }
        roomRepository.saveAndFlush(classroom);
    }

    @Transactional
    public void deleteRoom(int roomNo) {
        RoomEntity room = roomRepository.findByRoomNo(roomNo)
                .orElseThrow(() -> new RoomApiException(
                        RoomApiException.Code.ROOM_NOT_FOUND,
                        "Room " + roomNo + " was not found."));
        if (room instanceof LabEntity lab
                && allocationRepository.existsByLab_Id(lab.getId())) {
            throw new EquipmentAllocationException(
                    EquipmentAllocationException.Code.ALLOCATION_HISTORY_EXISTS,
                    "A laboratory with allocation history cannot be deleted.");
        }
        if (bookingRepository.existsByRoom_Id(room.getId())) {
            throw new RoomBookingException(
                    RoomBookingException.Code.ROOM_HAS_BOOKING_HISTORY,
                    "A room with booking history cannot be deleted.");
        }
        roomRepository.delete(room);
        roomRepository.flush();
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
        response.put("roomType", room.getRoomType().name());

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
            response.put(
                    "computers",
                    computerRepository.countCurrentlyAllocatedToLab(
                            lab.getId(), EquipmentAllocationStatus.ACTIVE));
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
