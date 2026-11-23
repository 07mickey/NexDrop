package com.nexdrop.domain.delivery.controller;

import com.nexdrop.domain.delivery.dto.DeliverySlotResponse;
import com.nexdrop.domain.delivery.service.DeliveryService;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * REST Controller for Delivery Slot operations.
 */
@RestController
@RequestMapping("/api/v1/delivery-slots")
@Tag(name = "Delivery Slots", description = "Endpoints for viewing available delivery windows and real-time capacities")
public class DeliverySlotController {

    private final DeliveryService deliveryService;

    public DeliverySlotController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @GetMapping("/available")
    @Operation(summary = "Get Available Delivery Slots", description = "Retrieves active delivery slots and remaining capacities for a given date")
    public ResponseEntity<List<DeliverySlotResponse>> listAvailableSlots(
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "date", required = false) LocalDate date) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
        }
        List<DeliverySlotResponse> slots = deliveryService.listAvailableSlots(societyId, date);
        return ResponseEntity.ok(slots);
    }
}
