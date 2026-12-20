package com.selassies.table.controller;

import com.selassies.table.controller.docs.TableReservationApi;
import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.selassies.table.dto.ReservationDetailResponse;
import com.selassies.table.dto.TableReservationRequest;
import com.selassies.table.model.BookingResult;
import com.selassies.table.service.ReservationService;


import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/tables/{tableId}/reservations")
public class TableReservationController implements TableReservationApi {
    
    private final ReservationService service;
    
    TableReservationController(ReservationService service){
        this.service = service;
    }
    
    @PostMapping
    public ResponseEntity<ReservationDetailResponse> create(
        @PathVariable Long tableId,
        @RequestHeader("Idempotency-Key") String idempotencyKey,
        @Valid @RequestBody TableReservationRequest request    
    ){
        
        BookingResult result = service.createForTable(
            tableId,
            idempotencyKey,
            request
        );

        URI location = ServletUriComponentsBuilder
            .fromCurrentContextPath()
            .path("/api/reservations/{id}")
            .buildAndExpand(result.reservation().id())
            .toUri();

        HttpStatus status = result.replayed()
            ? HttpStatus.OK
            : HttpStatus.CREATED;

        return ResponseEntity
            .status(status)
            .location(location)
            .body(result.reservation());
    }
}
