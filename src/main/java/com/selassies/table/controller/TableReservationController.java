package com.selassies.table.controller;

import java.net.URI;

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
import com.selassies.table.service.ReservationService;


import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/tables/{tableId}/reservations")
public class TableReservationController {
    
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
        
        ReservationDetailResponse created = service.createForTable(tableId, idempotencyKey,request);
        
        URI location = ServletUriComponentsBuilder
            .fromCurrentContextPath()
            .path("/api/reservations/{id}")
            .buildAndExpand(created.id())
            .toUri();
            
        return ResponseEntity
            .created(location)
            .body(created);    
    }
}
