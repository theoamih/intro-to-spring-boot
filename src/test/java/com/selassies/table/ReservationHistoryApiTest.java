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

// GET /api/reservations/{id}/history: every change is kept, in order.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReservationHistoryApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BODY = """
            {"tableId":4,"date":"2026-12-24","time":"19:00","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    @Test
    void seededReservationsStartWithARecordedEvent() throws Exception {
        mockMvc.perform(get("/api/reservations/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].event").value("RECORDED"))
                .andExpect(jsonPath("$[0].reservation.guestName").value("Ama Owusu"))
                .andExpect(jsonPath("$[0].reservation.status").value("CONFIRMED"));
    }

    @Test
    void keepsEverySnapshotThroughCreateUpdateAndCancel() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(put("/api/reservations/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("Yaa Boateng", "Yaa Mensah")))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/reservations/3"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/reservations/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].event").value("CREATED"))
                .andExpect(jsonPath("$[0].reservation.guestName").value("Yaa Boateng"))
                .andExpect(jsonPath("$[0].reservation.status").value("CONFIRMED"))
                .andExpect(jsonPath("$[1].event").value("UPDATED"))
                .andExpect(jsonPath("$[1].reservation.guestName").value("Yaa Mensah"))
                .andExpect(jsonPath("$[2].event").value("CANCELLED"))
                .andExpect(jsonPath("$[2].reservation.status").value("CANCELLED"))
                .andExpect(jsonPath("$[0].reservation.phone").value("******8776"))
                // The fixed time comes from TestClockConfig.
                .andExpect(jsonPath("$[0].timestamp").value("2026-12-01T10:00:00Z"));
    }

    @Test
    void aRejectedUpdateAddsNoEvent() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("19:00", "22:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4));

        mockMvc.perform(put("/api/reservations/4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("19:00", "19:30")))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/reservations/4/history"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].event").value("CREATED"));
    }

    @Test
    void returns404ForAReservationThatNeverExisted() throws Exception {
        mockMvc.perform(get("/api/reservations/99/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Reservation 99 not found"));
    }
}
