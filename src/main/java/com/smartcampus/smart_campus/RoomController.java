
package com.smartcampus.smart_campus;

import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class RoomController {

    // Create campus using our existing Java OOP classes
    private final Campus campus = college.createCampus();

    // GET: Display all rooms
    @GetMapping("/api/rooms")
    public List<Map<String, Object>> getRooms() {

        List<Map<String, Object>> roomList = new ArrayList<>();

        for (Building building : campus.getBuildings()) {

            for (Floor floor : building.getFloors()) {

                for (Room room : floor.getRooms()) {

                    Map<String, Object> roomData = new LinkedHashMap<>();

                    roomData.put("roomNo", room.getRoomNos());
                    roomData.put("floorNo", floor.getFloorNo());
                    roomData.put("building", building.getBuildingName());
                    roomData.put("lights", room.getLights());
                    roomData.put("fans", room.getFans());
                    roomData.put("doors", room.getDoors());
                    roomData.put("windows", room.getWindows());
                    roomData.put("cctvs", room.getCctvs());

                    if (room instanceof Classroom) {

                        Classroom classroom = (Classroom) room;

                        roomData.put("type", "Classroom");
                        roomData.put("capacity",
                                classroom.getCapacityOfStudents());
                        roomData.put("className",
                                classroom.getClassName());
                        roomData.put("teachingBoard",
                                classroom.getTeachingBoards());
                        roomData.put("projector",
                                classroom.getProjecters());

                    } else if (room instanceof Lab) {

                        Lab lab = (Lab) room;

                        roomData.put("type", "Lab");
                        roomData.put("labName", lab.getLabName());
                        roomData.put("capacity",
                                lab.getCapacityOfStudents());
                        roomData.put("computers",
                                lab.getComputers().size());
                    }

                    roomList.add(roomData);
                }
            }
        }

        return roomList;
    }

    // POST: Add a new classroom
    @PostMapping("/api/rooms")
    public String addRoom(@RequestBody Map<String, Object> data) {

        int roomNo = (int) data.get("roomNo");
        int lights = (int) data.get("lights");
        int fans = (int) data.get("fans");
        int doors = (int) data.get("doors");
        int windows = (int) data.get("windows");
        int cctvs = (int) data.get("cctvs");
        int capacity = (int) data.get("capacity");

        String className = (String) data.get("className");
        String board = (String) data.get("teachingBoard");
        boolean projector = (boolean) data.get("projector");

        Classroom classroom = new Classroom(
                roomNo,
                lights,
                fans,
                doors,
                windows,
                cctvs,
                capacity,
                className,
                board,
                projector
        );

        // Add classroom to the first building and first floor
        Floor floor = campus.getBuildings()
                .get(0)
                .getFloors()
                .get(0);

        floor.getRooms().add(classroom);

        return "Classroom " + roomNo + " added successfully!";
    }

    @DeleteMapping("/api/rooms/{roomNo}")
public String deleteRoom(@PathVariable int roomNo) {

    for (Building building : campus.getBuildings()) {
        for (Floor floor : building.getFloors()) {

            boolean removed = floor.getRooms().removeIf(
                room -> room.getRoomNos() == roomNo
            );

            if (removed) {
                return "Room " + roomNo + " deleted successfully!";
            }
        }
    }

    return "Room not found!";
}


@PutMapping("/api/rooms/{roomNo}")
public String updateRoom(
        @PathVariable int roomNo,
        @RequestBody Map<String, Object> data) {

    for (Building building : campus.getBuildings()) {
        for (Floor floor : building.getFloors()) {
            for (int i = 0; i < floor.getRooms().size(); i++) {

                Room room = floor.getRooms().get(i);

                if (room.getRoomNos() == roomNo) {

                    if (!(room instanceof Classroom)) {
                        return "Only classrooms can be updated!";
                    }

                    Classroom updatedClassroom = new Classroom(
                        roomNo,
                        ((Number) data.get("lights")).intValue(),
                        ((Number) data.get("fans")).intValue(),
                        ((Number) data.get("doors")).intValue(),
                        ((Number) data.get("windows")).intValue(),
                        ((Number) data.get("cctvs")).intValue(),
                        ((Number) data.get("capacity")).intValue(),
                        (String) data.get("className"),
                        (String) data.get("teachingBoard"),
                        (Boolean) data.get("projector")
                    );

                    floor.getRooms().set(i, updatedClassroom);

                    return "Classroom " + roomNo + " updated successfully!";
                }
            }
        }
    }

    return "Classroom not found!";
}

}
