package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.entity.BuildingEntity;
import com.smartcampus.smart_campus.entity.CampusEntity;
import com.smartcampus.smart_campus.entity.CampusRepository;
import com.smartcampus.smart_campus.entity.ClassroomEntity;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.FloorEntity;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomEntity;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CampusDataInitializer implements ApplicationRunner {

    private final CampusRepository campusRepository;

    public CampusDataInitializer(CampusRepository campusRepository) {
        this.campusRepository = campusRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Campus sourceCampus = college.createCampus();
        if (campusRepository.existsByCollegeCode(sourceCampus.getCollegeCode())) {
            return;
        }

        campusRepository.save(toEntity(sourceCampus));
    }

    private CampusEntity toEntity(Campus source) {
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
                    RoomEntity room = toRoomEntity(sourceRoom);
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

    private RoomEntity toRoomEntity(Room source) {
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

            List<ComputerEntity> computers = new ArrayList<>();
            for (Computer sourceComputer : sourceLab.getComputers()) {
                ComputerEntity computer = new ComputerEntity();
                computer.setComputerNO(sourceComputer.getComputerNO());
                computer.setRam(sourceComputer.getRam());
                computer.setStorage(sourceComputer.getStorage());
                computer.setProcessor(sourceComputer.getProcessor());
                computer.setLab(lab);
                computers.add(computer);
            }
            lab.setComputers(computers);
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
        return room;
    }
}
