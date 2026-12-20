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

// A table cannot be deleted, or made too small, while it has upcoming confirmed bookings.
// Seeded reservation 1 is a party of 4 on table 2 (4 seats).
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TableRulesApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void refusesToDeleteATableWithAnUpcomingBooking() throws Exception {
        mockMvc.perform(delete("/api/tables/2"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Table 2 has upcoming confirmed reservations"));

        mockMvc.perform(get("/api/tables/2"))
                .andExpect(status().isOk());
    }

    @Test
    void deletesATableOnceItsBookingIsCancelled() throws Exception {
        mockMvc.perform(delete("/api/reservations/1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/tables/2"))
                .andExpect(status().isNoContent());
    }

    @Test
    void refusesToMakeATableTooSmallForAnUpcomingBooking() throws Exception {
        mockMvc.perform(put("/api/tables/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"T2\",\"seats\":2,\"area\":\"Main floor\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Table 2 is too small for an upcoming confirmed reservation"));

        mockMvc.perform(get("/api/tables/2"))
                .andExpect(jsonPath("$.seats").value(4));
    }

    @Test
    void allowsChangingATableWhenItsBookingsStillFit() throws Exception {
        mockMvc.perform(put("/api/tables/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"T2 by the bar\",\"seats\":4,\"area\":\"Main floor\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("T2 by the bar"));
    }
}
