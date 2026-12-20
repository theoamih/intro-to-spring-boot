package com.selassies.table;

import com.selassies.table.repository.IdempotencyKeyRepository;
import com.selassies.table.repository.ReservationHistoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// If a save fails partway through, nothing is left half-written.
// The repositories are spies: the real objects, except that one call can be made to fail on purpose.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReservationAtomicityApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private ReservationHistoryRepository histories;

    @MockitoSpyBean
    private IdempotencyKeyRepository idempotencyKeys;

    private static final String BODY = """
            {"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    private static MockHttpServletRequestBuilder book(String key) {
        return post("/api/tables/4/reservations")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY);
    }

    // The failing request is not handled by the exception handler, so MockMvc rethrows it.
    @Test
    void aBookingWhoseHistoryCannotBeSavedLeavesNothingBehind() throws Exception {
        doThrow(new IllegalStateException("history store unavailable"))
                .doCallRealMethod()
                .when(histories)
                .append(any(), any());

        assertThrows(Exception.class, () -> mockMvc.perform(book("key-1")));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/reservations/3/history"))
                .andExpect(status().isNotFound());

        mockMvc.perform(book("key-1"))
                .andExpect(status().isCreated());
    }

    @Test
    void aBookingWhoseKeyCannotBeSavedLeavesNothingBehind() throws Exception {
        doThrow(new IllegalStateException("key store unavailable"))
                .doCallRealMethod()
                .when(idempotencyKeys)
                .save(any(), any());

        assertThrows(Exception.class, () -> mockMvc.perform(book("key-1")));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(book("key-1"))
                .andExpect(status().isCreated());
    }

    // The key is written, then the save fails: the key must not be left pointing at a removed booking.
    @Test
    void aKeyWrittenBeforeItsSaveFailsIsRemovedToo() throws Exception {
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("key store failed after writing");
        })
                .doCallRealMethod()
                .when(idempotencyKeys)
                .save(any(), any());

        assertThrows(Exception.class, () -> mockMvc.perform(book("key-1")));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(book("key-1"))
                .andExpect(status().isCreated());
    }

    // The UPDATED event is written, then the save fails: the history must not show an update that was undone.
    @Test
    void anUpdateEventWrittenBeforeItsSaveFailsIsRemovedToo() throws Exception {
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("history store failed after writing");
        })
                .when(histories)
                .append(any(), any());

        assertThrows(Exception.class, () -> mockMvc.perform(put("/api/reservations/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tableId":2,"date":"2026-12-12","time":"19:00","partySize":4,
                         "guestName":"Ama Mensah","phone":"0244000111"}
                        """)));

        mockMvc.perform(get("/api/reservations/1/history"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].event").value("RECORDED"));

        mockMvc.perform(get("/api/reservations/1"))
                .andExpect(jsonPath("$.guestName").value("Ama Owusu"));
    }

    @Test
    void anUpdateWhoseHistoryCannotBeSavedKeepsTheOriginal() throws Exception {
        doThrow(new IllegalStateException("history store unavailable"))
                .when(histories)
                .append(any(), any());

        assertThrows(Exception.class, () -> mockMvc.perform(put("/api/reservations/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tableId":2,"date":"2026-12-12","time":"19:00","partySize":4,
                         "guestName":"Ama Mensah","phone":"0244000111"}
                        """)));

        mockMvc.perform(get("/api/reservations/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Ama Owusu"));
    }

    @Test
    void aCancellationWhoseHistoryCannotBeSavedKeepsTheBookingConfirmed() throws Exception {
        doThrow(new IllegalStateException("history store unavailable"))
                .when(histories)
                .append(any(), any());

        assertThrows(Exception.class, () -> mockMvc.perform(delete("/api/reservations/1")));

        mockMvc.perform(get("/api/reservations/1"))
                .andExpect(status().isOk());
    }
}
