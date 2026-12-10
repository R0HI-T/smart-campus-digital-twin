package com.smartcampus.smart_campus;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RoomControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createsValidClassroom() throws Exception {
        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRoom(210, "New Classroom")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message")
                        .value("Classroom 210 added successfully"));

        mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.roomNo == 210)].className")
                        .value(hasItem("New Classroom")))
                .andExpect(jsonPath("$[?(@.roomNo == 210)].capacity")
                        .value(hasItem(40)))
                .andExpect(jsonPath("$[?(@.roomNo == 210)].floorNo")
                        .value(hasItem(0)))
                .andExpect(jsonPath("$[?(@.roomNo == 210)].building")
                        .value(hasItem("Under Graduation (UG Building)")));
    }

    @Test
    void rejectsInvalidClassroomWithoutSavingIt() throws Exception {
        String invalidRoom = """
                {
                  "roomNo": 777,
                  "lights": 0,
                  "fans": 12,
                  "doors": -1,
                  "windows": -2,
                  "cctvs": 9,
                  "capacity": 150,
                  "className": " ",
                  "teachingBoard": "Chalk",
                  "projector": true
                }
                """;

        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidRoom))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.lights")
                        .value("Lights must be greater than 0"))
                .andExpect(jsonPath("$.errors.fans")
                        .value("Fans must be between 1 and 9"))
                .andExpect(jsonPath("$.errors.doors")
                        .value("Doors must be zero or greater"))
                .andExpect(jsonPath("$.errors.windows")
                        .value("Windows must be zero or greater"))
                .andExpect(jsonPath("$.errors.cctvs")
                        .value("CCTV must be between 1 and 7"))
                .andExpect(jsonPath("$.errors.capacity")
                        .value("Capacity must be between 1 and 100"))
                .andExpect(jsonPath("$.errors.className")
                        .value("Class name is required"))
                .andExpect(jsonPath("$.errors.teachingBoard")
                        .value("Teaching board must be Black Board, White Board, or Smart Board"));

        mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.roomNo == 777)]").isEmpty())
                .andExpect(jsonPath("$[?(@.roomNo == 101)].className")
                        .value(hasItem("B.tech(CSE)")));
    }

    @Test
    void rejectsDuplicateRoomNumber() throws Exception {
        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRoom(101, "Duplicate CSE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Room number 101 already exists"));

        mockMvc.perform(get("/api/rooms"))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].className")
                        .value(hasItem("B.tech(CSE)")));
    }

    @Test
    void updatesValidClassroom() throws Exception {
        String update = """
                {
                  "lights": 5,
                  "fans": 4,
                  "doors": 1,
                  "windows": 4,
                  "cctvs": 2,
                  "capacity": 80,
                  "className": "Updated CSE",
                  "teachingBoard": "White Board",
                  "projector": false
                }
                """;

        mockMvc.perform(put("/api/rooms/101")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value("Classroom 101 updated successfully"));

        mockMvc.perform(get("/api/rooms"))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].className")
                        .value(hasItem("Updated CSE")))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].lights")
                        .value(hasItem(5)))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].capacity")
                        .value(hasItem(80)))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].teachingBoard")
                        .value(hasItem("White Board")))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].projector")
                        .value(hasItem(false)));
    }

    @Test
    void invalidUpdatePreservesExistingClassroom() throws Exception {
        String update = """
                {
                  "lights": 8,
                  "fans": 15,
                  "doors": 2,
                  "windows": 3,
                  "cctvs": 2,
                  "capacity": 70,
                  "className": "Should Not Save",
                  "teachingBoard": "White Board",
                  "projector": false
                }
                """;

        mockMvc.perform(put("/api/rooms/101")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fans")
                        .value("Fans must be between 1 and 9"));

        mockMvc.perform(get("/api/rooms"))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].className")
                        .value(hasItem("B.tech(CSE)")))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].lights")
                        .value(hasItem(1)))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].fans")
                        .value(hasItem(6)))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].capacity")
                        .value(hasItem(60)))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].projector")
                        .value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].className")
                        .value(not(hasItem("Should Not Save"))));
    }

    @Test
    void updatingMissingRoomReturnsNotFound() throws Exception {
        mockMvc.perform(put("/api/rooms/9999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRoom(9999, "Missing Room")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Room 9999 not found"));
    }

    @Test
    void deletingMissingRoomReturnsNotFound() throws Exception {
        mockMvc.perform(delete("/api/rooms/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Room 9999 not found"));

        mockMvc.perform(get("/api/rooms"))
                .andExpect(jsonPath("$[?(@.roomNo == 101)].className")
                        .value(hasItem("B.tech(CSE)")));
    }

    private static String validRoom(int roomNo, String className) {
        return """
                {
                  "roomNo": %d,
                  "lights": 4,
                  "fans": 4,
                  "doors": 1,
                  "windows": 2,
                  "cctvs": 2,
                  "capacity": 40,
                  "className": "%s",
                  "teachingBoard": "White Board",
                  "projector": false
                }
                """.formatted(roomNo, className);
    }
}
