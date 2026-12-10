package com.smartcampus.smart_campus;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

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
    public ResponseEntity<Map<String, Object>> addRoom(
            @RequestBody ClassroomRequest request) {

        Map<String, String> errors = validate(request, true);

        if (request.roomNo() != null && request.roomNo() >= 1
                && roomExists(request.roomNo())) {
            if (errors.isEmpty()) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(message("Room number " + request.roomNo()
                                + " already exists"));
            }
            errors.put("roomNo", "Room number " + request.roomNo()
                    + " already exists");
        }

        if (!errors.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(message("Validation failed", errors));
        }

        Classroom classroom = new Classroom(
                request.roomNo(),
                request.lights(),
                request.fans(),
                request.doors(),
                request.windows(),
                request.cctvs(),
                request.capacity(),
                request.className(),
                request.teachingBoard(),
                request.projector()
        );

        // Add classroom to the first building and first floor
        Floor floor = campus.getBuildings()
                .get(0)
                .getFloors()
                .get(0);

        floor.getRooms().add(classroom);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(message("Classroom " + request.roomNo()
                        + " added successfully"));
    }

    @DeleteMapping("/api/rooms/{roomNo}")
    public ResponseEntity<Map<String, Object>> deleteRoom(
            @PathVariable int roomNo) {

        for (Building building : campus.getBuildings()) {
            for (Floor floor : building.getFloors()) {

                boolean removed = floor.getRooms().removeIf(
                        room -> room.getRoomNos() == roomNo
                );

                if (removed) {
                    return ResponseEntity.ok(message(
                            "Room " + roomNo + " deleted successfully"));
                }
            }
        }

        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(message("Room " + roomNo + " not found"));
    }

    @PutMapping("/api/rooms/{roomNo}")
    public ResponseEntity<Map<String, Object>> updateRoom(
            @PathVariable int roomNo,
            @RequestBody ClassroomRequest request) {

        for (Building building : campus.getBuildings()) {
            for (Floor floor : building.getFloors()) {
                for (int i = 0; i < floor.getRooms().size(); i++) {

                    Room room = floor.getRooms().get(i);

                    if (room.getRoomNos() != roomNo) {
                        continue;
                    }

                    if (!(room instanceof Classroom)) {
                        return ResponseEntity.badRequest()
                                .body(message("Only classrooms can be updated"));
                    }

                    Map<String, String> errors = validate(request, false);
                    if (!errors.isEmpty()) {
                        return ResponseEntity.badRequest()
                                .body(message("Validation failed", errors));
                    }

                    Classroom updatedClassroom = new Classroom(
                            roomNo,
                            request.lights(),
                            request.fans(),
                            request.doors(),
                            request.windows(),
                            request.cctvs(),
                            request.capacity(),
                            request.className(),
                            request.teachingBoard(),
                            request.projector()
                    );

                    floor.getRooms().set(i, updatedClassroom);

                    return ResponseEntity.ok(message(
                            "Classroom " + roomNo + " updated successfully"));
                }
            }
        }

        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(message("Room " + roomNo + " not found"));
    }

    private boolean roomExists(int roomNo) {
        for (Building building : campus.getBuildings()) {
            for (Floor floor : building.getFloors()) {
                for (Room room : floor.getRooms()) {
                    if (room.getRoomNos() == roomNo) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private Map<String, String> validate(ClassroomRequest request, boolean creating) {
        Map<String, String> errors = new LinkedHashMap<>();

        if (creating) {
            if (request.roomNo() == null) {
                errors.put("roomNo", "Room number is required");
            } else if (request.roomNo() < 1) {
                errors.put("roomNo", "Room number must be 1 or greater");
            }
        }

        putError(errors, "lights", Room.lightsError(request.lights()));
        putError(errors, "fans", Room.fansError(request.fans()));
        putError(errors, "doors", Room.doorsError(request.doors()));
        putError(errors, "windows", Room.windowsError(request.windows()));
        putError(errors, "cctvs", Room.cctvError(request.cctvs()));
        putError(errors, "capacity", Classroom.capacityError(request.capacity()));
        putError(errors, "className", Classroom.classNameError(request.className()));
        putError(errors, "teachingBoard",
                Classroom.teachingBoardError(request.teachingBoard()));

        if (request.projector() == null) {
            errors.put("projector", "Projector is required");
        }

        return errors;
    }

    private static void putError(
            Map<String, String> errors, String field, String error) {
        if (error != null) {
            errors.put(field, error);
        }
    }

    private static Map<String, Object> message(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", message);
        return body;
    }

    private static Map<String, Object> message(
            String message, Map<String, String> errors) {
        Map<String, Object> body = message(message);
        body.put("errors", errors);
        return body;
    }
}

record ClassroomRequest(
        Integer roomNo,
        Integer lights,
        Integer fans,
        Integer doors,
        Integer windows,
        Integer cctvs,
        Integer capacity,
        String className,
        String teachingBoard,
        Boolean projector
) {
}

@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> unreadableBody(
            HttpMessageNotReadableException exception) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message",
                "Request body is invalid JSON or has the wrong field types");
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, Object>> badRoomNumber(
            MethodArgumentTypeMismatchException exception) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Room number must be a whole number");
        return ResponseEntity.badRequest().body(body);
    }
}
