package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.dto.ClassroomRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping("/api/rooms")
    public List<Map<String, Object>> getRooms() {
        return roomService.getRooms();
    }

    @PostMapping("/api/rooms")
    public ResponseEntity<String> addRoom(
            @Validated(ClassroomRequest.Create.class) @RequestBody ClassroomRequest request) {
        roomService.createClassroom(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body("Classroom " + request.roomNo() + " added successfully!");
    }

    @DeleteMapping("/api/rooms/{roomNo}")
    public ResponseEntity<String> deleteRoom(@PathVariable int roomNo) {
        roomService.deleteRoom(roomNo);
        return ResponseEntity.ok("Room " + roomNo + " deleted successfully!");
    }

    @PutMapping("/api/rooms/{roomNo}")
    public ResponseEntity<String> updateRoom(
            @PathVariable int roomNo,
            @Validated(ClassroomRequest.Update.class) @RequestBody ClassroomRequest request) {
        roomService.updateClassroom(roomNo, request);
        return ResponseEntity.ok("Classroom " + request.roomNo() + " updated successfully!");
    }
}
