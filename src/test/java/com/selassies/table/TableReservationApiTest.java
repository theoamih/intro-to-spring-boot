package com.selassies.table;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// POST /api/tables/{tableId}/reservations: retry safety with the Idempotency-Key.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TableReservationApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BODY = """
            {"date":"2026-12-24","time":"19:30","partySize":3,
             "guestName":"Yaa Boateng","phone":"0209988776"}
            """;

    // Table 4, so the table id can't be confused with the new reservation id (3).
    private static MockHttpServletRequestBuilder book(String key, String body) {
        return post("/api/tables/4/reservations")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void createsAReservationWithLocation() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/reservations/3")))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.tableId").value(4))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(get("/api/reservations/3"))
                .andExpect(status().isOk());
    }

    @Test
    void aRetryWithTheSameKeyDoesNotCreateADuplicate() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Location", endsWith("/api/reservations/3")))
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void aRetryWrittenDifferentlyIsStillTheSameAttempt() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(book("key-1", BODY.replace("\"19:30\"", "\"19:30:00\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(book("key-1", BODY.replace("Yaa Boateng", "Yaa Boateng ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));
    }

    @Test
    void storesTheTrimmedNameAndPhoneItCompares() throws Exception {
        mockMvc.perform(book("key-1", BODY
                        .replace("Yaa Boateng", "  Yaa Boateng  ")
                        .replace("0209988776", " 0209988776 ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guestName").value("Yaa Boateng"))
                .andExpect(jsonPath("$.phone").value("0209988776"));
    }

    @Test
    void aRetryAfterAnEditReturnsTheCurrentDetails() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(put("/api/reservations/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tableId":4,"date":"2026-12-24","time":"19:30","partySize":3,
                                 "guestName":"Yaa Mensah","phone":"0209988776"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.guestName").value("Yaa Mensah"));
    }

    @Test
    void aNewKeyAfterCancellationCreatesANewReservation() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(delete("/api/reservations/3"))
                .andExpect(status().isNoContent());

        mockMvc.perform(book("key-2", BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void rejectsTheSameKeyWithDifferentDetails() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(book("key-1", BODY.replace("19:30", "21:00")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.message").value("Idempotency key already used with different booking details"));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].time").value("19:30:00"));
    }

    @Test
    void aDifferentKeyForATakenSeatingGets409() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(book("key-2", BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void aRejectedAttemptDoesNotStoreItsKey() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(book("key-2", BODY))
                .andExpect(status().isConflict());

        mockMvc.perform(book("key-2", BODY.replace("19:30", "22:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void requiresTheIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/tables/4/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("An idempotency key is required."));

        mockMvc.perform(book("   ", BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("An idempotency key is required."));
    }

    @Test
    void rejectsAnIdempotencyKeyThatIsTooLong() throws Exception {
        mockMvc.perform(book("k".repeat(101), BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("An idempotency key can be at most 100 characters."));
    }

    @Test
    void rejectsAPhoneThatIsNotANumber() throws Exception {
        mockMvc.perform(book("key-1", BODY.replace("0209988776", "call me")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void returns404ForAnUnknownTable() throws Exception {
        mockMvc.perform(post("/api/tables/99/reservations")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Table 99 not found"));
    }

    @Test
    void rejectsInvalidInputWithFieldDetail() throws Exception {
        mockMvc.perform(book("key-1", "{\"partySize\":0,\"guestName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").exists())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsAnInvalidDateInTheBody() throws Exception {
        mockMvc.perform(book("key-1", BODY.replace("2026-12-24", "not-a-date")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request"))
                .andExpect(jsonPath("$.fields.date").value("Invalid value."));
    }

    @Test
    void rejectsAnInvalidTimeInTheBody() throws Exception {
        mockMvc.perform(book("key-1", BODY.replace("19:30", "25:99")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").value("Invalid value."));
    }

    @Test
    void rejectsAValueOfTheWrongType() throws Exception {
        mockMvc.perform(book("key-1", BODY.replace("\"partySize\":3", "\"partySize\":\"three\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").value("Invalid value."));
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(book("key-1", "{\"date\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Request body is missing or is not valid JSON"))
                .andExpect(jsonPath("$.fields").isEmpty());
    }

    @Test
    void rejectsAPartyLargerThanTheTable() throws Exception {
        mockMvc.perform(post("/api/tables/1/reservations")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.partySize").exists());
    }

    @Test
    void rejectsADateInThePast() throws Exception {
        mockMvc.perform(book("key-1", BODY.replace("2026-12-24", "2026-11-30")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.date").value("Reservation date cannot be in the past."));
    }

    @Test
    void rejectsATimeThatHasPassedToday() throws Exception {
        mockMvc.perform(book("key-1", BODY
                        .replace("2026-12-24", "2026-12-01")
                        .replace("19:30", "09:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.time").value("Reservation time cannot be in the past."));
    }

    @Test
    void aLateRetryAfterCancellationReturnsTheCancelledBooking() throws Exception {
        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/reservations/3"))
                .andExpect(status().isNoContent());

        mockMvc.perform(book("key-1", BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void twoSimultaneousRequestsWithTheSameKeyCreateOneBooking() throws Exception {
        List<Integer> statuses = sendTogether("key-1", "key-1");

        assertThat(statuses, containsInAnyOrder(201, 200));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void twoSimultaneousRequestsForTheSameSeatingBookItOnce() throws Exception {
        List<Integer> statuses = sendTogether("key-1", "key-2");

        assertThat(statuses, containsInAnyOrder(201, 409));

        mockMvc.perform(get("/api/reservations").param("date", "2026-12-24"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    // Starts both requests on separate threads at the same moment and returns their status codes.
    private List<Integer> sendTogether(String firstKey, String secondKey) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<Integer> first = pool.submit(() -> {
                start.await();
                return mockMvc.perform(book(firstKey, BODY))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });

            Future<Integer> second = pool.submit(() -> {
                start.await();
                return mockMvc.perform(book(secondKey, BODY))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });

            start.countDown();

            return List.of(
                    first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)
            );
        } finally {
            pool.shutdown();
        }
    }
}
