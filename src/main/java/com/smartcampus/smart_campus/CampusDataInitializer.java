package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.entity.BuildingEntity;
import com.smartcampus.smart_campus.entity.CampusEntity;
import com.smartcampus.smart_campus.entity.CampusRepository;
import com.smartcampus.smart_campus.entity.ClassroomEntity;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.DataSizeUnit;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationSource;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.FloorEntity;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(1)
public class CampusDataInitializer implements ApplicationRunner {

    private final CampusRepository campusRepository;
    private final ComputerRepository computerRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentAllocationRepository allocationRepository;
    private final RoomRepository roomRepository;

    public CampusDataInitializer(
            CampusRepository campusRepository,
            ComputerRepository computerRepository,
            EquipmentRepository equipmentRepository,
            EquipmentAllocationRepository allocationRepository,
            RoomRepository roomRepository) {
        this.campusRepository = campusRepository;
        this.computerRepository = computerRepository;
        this.equipmentRepository = equipmentRepository;
        this.allocationRepository = allocationRepository;
        this.roomRepository = roomRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Campus sourceCampus = college.createCampus();
        if (campusRepository.existsByCollegeCode(sourceCampus.getCollegeCode())) {
            return;
        }

        List<SeededComputer> seededComputers = new ArrayList<>();
        campusRepository.saveAndFlush(toEntity(sourceCampus, seededComputers));
        for (SeededComputer seededComputer : seededComputers) {
            seedComputer(seededComputer);
        }
    }

    private CampusEntity toEntity(Campus source, List<SeededComputer> seededComputers) {
        CampusEntity campus = new CampusEntity();
        campus.setCampusName(source.getCampusName());
        campus.setLocation(source.getLocation());
        campus.setStudentCapacity(source.getStudentCapacity());
        campus.setCollegeCode(source.getCollegeCode());

        List<BuildingEntity> buildings = new ArrayList<>();
        for (Building sourceBuilding : source.getBuildings()) {
            BuildingEntity building = new BuildingEntity();
            building.setBuildingName(sourceBuilding.getBuildingName());
            building.setCampus(campus);

            List<FloorEntity> floors = new ArrayList<>();
            for (Floor sourceFloor : sourceBuilding.getFloors()) {
                FloorEntity floor = new FloorEntity();
                floor.setFloorNo(sourceFloor.getFloorNo());
                floor.setBuilding(building);

                List<RoomEntity> rooms = new ArrayList<>();
                for (Room sourceRoom : sourceFloor.getRooms()) {
                    RoomEntity room = toRoomEntity(sourceRoom, seededComputers);
                    room.setFloor(floor);
                    rooms.add(room);
                }

                floor.setRooms(rooms);
                floors.add(floor);
            }

            building.setFloors(floors);
            buildings.add(building);
        }

        campus.setBuildings(buildings);
        return campus;
    }

    private RoomEntity toRoomEntity(Room source, List<SeededComputer> seededComputers) {
        RoomEntity room;
        if (source instanceof Classroom) {
            Classroom sourceClassroom = (Classroom) source;
            ClassroomEntity classroom = new ClassroomEntity();
            classroom.setCapacityOfStudents(sourceClassroom.getCapacityOfStudents());
            classroom.setClassName(sourceClassroom.getClassName());
            classroom.setTeachingBoard(sourceClassroom.getTeachingBoards());
            classroom.setProjector(sourceClassroom.getProjecters());
            room = classroom;
        } else if (source instanceof Lab) {
            Lab sourceLab = (Lab) source;
            LabEntity lab = new LabEntity();
            lab.setLabName(sourceLab.getLabName());
            lab.setCapacityOfStudents(sourceLab.getCapacityOfStudents());

            for (Computer sourceComputer : sourceLab.getComputers()) {
                seededComputers.add(new SeededComputer(
                        source.getRoomNos(),
                        sourceComputer.getComputerNO(),
                        sourceComputer.getRam(),
                        sourceComputer.getStorage(),
                        sourceComputer.getProcessor()));
            }
            room = lab;
        } else {
            throw new IllegalArgumentException(
                    "Unsupported room type: " + source.getClass().getName());
        }

        room.setRoomNo(source.getRoomNos());
        room.setLights(source.getLights());
        room.setFans(source.getFans());
        room.setDoor(source.getDoors());
        room.setWindow(source.getWindows());
        room.setCctv(source.getCctvs());
        room.setRoomType(room instanceof LabEntity ? RoomType.LAB : RoomType.CLASSROOM);
        return room;
    }

    private void seedComputer(SeededComputer seededComputer) {
        RoomEntity room = roomRepository.findByRoomNo(seededComputer.roomNumber())
                .orElseThrow(() -> new IllegalStateException(
                        "Seeded computer lab room " + seededComputer.roomNumber()
                                + " was not persisted."));
        if (!(room instanceof LabEntity lab)) {
            throw new IllegalStateException(
                    "Seeded computer room " + seededComputer.roomNumber()
                            + " is not a lab.");
        }

        ComputerEntity computer = new ComputerEntity();
        computer.setComputerNO(seededComputer.computerNumber());
        computer.setRam(seededComputer.ram());
        computer.setRamUnit(DataSizeUnit.GB);
        computer.setStorage(seededComputer.storage());
        computer.setStorageUnit(DataSizeUnit.GB);
        computer.setProcessor(seededComputer.processor());
        computerRepository.saveAndFlush(computer);

        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag("CMP-" + computer.getId());
        equipment.setCategory(EquipmentCategory.COMPUTER);
        equipment.setEquipmentName(
                "Computer " + computer.getComputerNO() + " (ID " + computer.getId() + ")");
        equipment.setStatus(EquipmentStatus.UNKNOWN);
        equipmentRepository.saveAndFlush(equipment);

        computer.setEquipment(equipment);
        computerRepository.saveAndFlush(computer);

        EquipmentAllocationEntity allocation = new EquipmentAllocationEntity();
        allocation.setEquipment(equipment);
        allocation.setLab(lab);
        allocation.setStatus(EquipmentAllocationStatus.ACTIVE);
        allocation.setAllocatedAt(Instant.now());
        allocation.setSource(EquipmentAllocationSource.LEGACY_BACKFILL);
        allocationRepository.saveAndFlush(allocation);
    }

    private record SeededComputer(
            int roomNumber,
            int computerNumber,
            int ram,
            int storage,
            String processor) {
    }
}
