package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GET /api/availability: the improvement beyond the brief.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvailabilityApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BOOK_TABLE_3 = """
            {"tableId":3,"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    @Test
    void listsEveryTableWhenNothingIsBooked() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24")
                        .param("time", "19:30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].label").value("T1"));
    }

    @Test
    void leavesOutATableForTheWholeSeating() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BOOK_TABLE_3))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24")
                        .param("time", "19:30"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].id", not(hasItem(3))));

        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24")
                        .param("time", "20:30"))
                .andExpect(jsonPath("$[*].id", not(hasItem(3))));

        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24")
                        .param("time", "21:30"))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void aCancelledBookingFreesTheTable() throws Exception {
        mockMvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BOOK_TABLE_3))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/reservations/3"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24")
                        .param("time", "19:30"))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void requiresBothParameters() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").value("This parameter is required."));
    }

    @Test
    void rejectsASeatingInThePast() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-11-30")
                        .param("time", "19:30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").value("Reservation date cannot be in the past."));
    }

    @Test
    void rejectsValuesThatAreNotADateOrTime() throws Exception {
        mockMvc.perform(get("/api/availability")
                        .param("date", "abc")
                        .param("time", "19:30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists());

        mockMvc.perform(get("/api/availability")
                        .param("date", "2026-12-24")
                        .param("time", "25:99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").exists());
    }
}
