package com.smartcampus.smart_campus;

import java.util.List;
import java.util.Map;
import java.time.Instant;
import com.smartcampus.smart_campus.dto.AvailableRoomResponse;
import com.smartcampus.smart_campus.dto.ClassroomRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping("/api/rooms")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public List<Map<String, Object>> getRooms() {
        return roomService.getRooms();
    }

    @GetMapping("/api/rooms/available")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public List<AvailableRoomResponse> getAvailableRooms(
            @RequestParam Instant startAt,
            @RequestParam Instant endAt) {
        return roomService.getAvailableRooms(startAt, endAt);
    }

    @PostMapping("/api/rooms")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> addRoom(
            @Validated(ClassroomRequest.Create.class) @RequestBody ClassroomRequest request) {
        roomService.createClassroom(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body("Classroom " + request.roomNo() + " added successfully!");
    }

    @DeleteMapping("/api/rooms/{roomNo}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> deleteRoom(@PathVariable int roomNo) {
        roomService.deleteRoom(roomNo);
        return ResponseEntity.ok("Room " + roomNo + " deleted successfully!");
    }

    @PutMapping("/api/rooms/{roomNo}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> updateRoom(
            @PathVariable int roomNo,
            @Validated(ClassroomRequest.Update.class) @RequestBody ClassroomRequest request) {
        roomService.updateClassroom(roomNo, request);
        return ResponseEntity.ok("Classroom " + request.roomNo() + " updated successfully!");
    }
}
