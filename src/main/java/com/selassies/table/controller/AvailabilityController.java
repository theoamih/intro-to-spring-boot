package com.selassies.table.controller;

import com.selassies.table.controller.docs.AvailabilityApi;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.service.ReservationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequestMapping("/api/availability")
public class AvailabilityController implements AvailabilityApi {

    private final ReservationService service;

    public AvailabilityController(ReservationService service) {
        this.service = service;
    }

    @GetMapping
    public List<TableResponse> available(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time
    ) {
        return service.availableTables(date, time);
    }
}
