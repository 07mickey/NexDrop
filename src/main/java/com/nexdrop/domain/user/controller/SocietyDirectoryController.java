package com.nexdrop.domain.user.controller;

import com.nexdrop.domain.user.dto.ApartmentUnitSummaryResponse;
import com.nexdrop.domain.user.dto.ResidentSummaryResponse;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST Controller for society directory lookups (residents and apartment units).
 * Enables reception desk and administrators to search and select verified residents
 * without hardcoding user or flat identifiers.
 */
@RestController
@RequestMapping("/api/v1/society")
@Tag(name = "Society Directory", description = "Endpoints for staff and admin to query residents and apartment units")
@Transactional(readOnly = true)
public class SocietyDirectoryController {

    private final UserRepository userRepository;
    private final ApartmentUnitRepository unitRepository;

    public SocietyDirectoryController(UserRepository userRepository, ApartmentUnitRepository unitRepository) {
        this.userRepository = userRepository;
        this.unitRepository = unitRepository;
    }

    @GetMapping("/residents")
    @Operation(summary = "List Society Residents", description = "Reception and admin staff search or list registered residents in the society")
    public ResponseEntity<List<ResidentSummaryResponse>> listResidents(
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "query", required = false) String query) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
        }

        String search = query != null ? query.trim().toLowerCase() : null;

        List<ResidentSummaryResponse> residents = userRepository.findResidentsWithUnitAndBuilding(societyId, UserRole.RESIDENT)
                .stream()
                .filter(u -> u.isActive() && u.getUnit() != null && u.isUnitVerified())
                .filter(u -> search == null || search.isEmpty()
                        || u.getFullName().toLowerCase().contains(search)
                        || u.getPhoneNumber().contains(search)
                        || (u.getUnit() != null && u.getUnit().getUnitNumber().toLowerCase().contains(search)))
                .map(ResidentSummaryResponse::fromEntity)
                .toList();

        return ResponseEntity.ok(residents);
    }

    @GetMapping("/units")
    @Operation(summary = "List Society Units", description = "Reception and admin staff list apartment units in the society")
    public ResponseEntity<List<ApartmentUnitSummaryResponse>> listUnits(
            @RequestParam("societyId") Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
        }

        List<ApartmentUnitSummaryResponse> units = unitRepository.findBySocietyIdWithBuilding(societyId)
                .stream()
                .map(ApartmentUnitSummaryResponse::fromEntity)
                .toList();

        return ResponseEntity.ok(units);
    }
}
