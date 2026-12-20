package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The booking rules added to the existing endpoints: overlap, capacity and cancellation.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReservationRulesApiTest {

    @Autowired
    private MockMvc mockMvc;

    // Party of 3, so it fits tables 2, 3 and 4 but not table 1 (2 seats).
    private static String body(long tableId, String date, String time) {
        return """
                {"tableId":%d,"date":"%s","time":"%s","partySize":3,
                 "guestName":"Yaa Boateng","phone":"0209988776"}
                """.formatted(tableId, date, time);
    }

    @Test
    void rejectsAnOverlappingBookingOnTheSameTable() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "20:30")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Table 4 is already reserved during the requested seating"));
    }

    @Test
    void allowsBackToBackBookings() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "21:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void allowsTheSameTimeOnADifferentTable() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(3, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void detectsOverlapAcrossMidnight() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "23:00")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-25", "00:30")))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-25", "01:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsAnUpdateOntoAnOccupiedSeatingAndKeepsTheOriginal() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "22:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4));

        mockMvc.perform(put("/api/reservations/4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:30")))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/reservations/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.time").value("22:00:00"));
    }

    @Test
    void anUpdateDoesNotClashWithItself() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/reservations/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tableId":4,"date":"2026-12-24","time":"19:00","partySize":3,
                                 "guestName":"Yaa Mensah","phone":"0209988776"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Yaa Mensah"));
    }

    @Test
    void rejectsANewBookingInThePast() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-11-30", "19:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").value("Reservation date cannot be in the past."));
    }

    @Test
    void rejectsReschedulingIntoThePastAndKeepsTheOriginal() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(put("/api/reservations/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-11-30", "19:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").value("Reservation date cannot be in the past."));

        mockMvc.perform(get("/api/reservations/3"))
                .andExpect(jsonPath("$.date").value("2026-12-24"));
    }

    @Test
    void rejectsAPartyLargerThanTheTable() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, "2026-12-24", "19:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").value("Party size exceeds the table's seating capacity."));
    }

    @Test
    void rejectsAnUpdateThatMakesThePartyTooLarge() throws Exception {
        mockMvc.perform(put("/api/reservations/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tableId":2,"date":"2026-12-12","time":"19:00","partySize":5,
                                 "guestName":"Ama Owusu","phone":"0244000111"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void allowsANameChangeAfterTheTableWasMadeSmaller() throws Exception {
        mockMvc.perform(put("/api/tables/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"T2\",\"seats\":2,\"area\":\"Main floor\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/reservations/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tableId":2,"date":"2026-12-12","time":"19:00","partySize":4,
                                 "guestName":"Ama O.","phone":"0244000111"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Ama O."));
    }

    @Test
    void cancellingHidesTheReservationFromTheExistingEndpoints() throws Exception {
        mockMvc.perform(delete("/api/reservations/1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/reservations/1"))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/reservations/1"))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/reservations/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(2, "2026-12-12", "19:00")))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/reservations"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void cancellingFreesTheSeating() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/reservations/3"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(4, "2026-12-24", "19:00")))
                .andExpect(status().isCreated());
    }
}
