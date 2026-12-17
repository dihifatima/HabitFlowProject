package org.emsi.HabitFlowProject.controller.facade;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordPageResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitRecordUpdateRequest;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.service.facade.HabitRecordService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/client")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
@Tag(name = "Réalisations")
@SecurityRequirement(name = "BearerAuth")
@ApiResponse(responseCode = "400", description = "Données, dates ou paramètres invalides")
@ApiResponse(responseCode = "401", description = "Session absente ou invalide")
@ApiResponse(responseCode = "403", description = "Rôle ou statut du compte interdit")
@ApiResponse(responseCode = "404", description = "Habitude ou réalisation inaccessible ou absente")
public class HabitRecordController {
    private static final String HABIT_RECORDS = "/habits/{habitId}/records";
    private static final String RECORD = "/records/{recordId}";
    private static final Sort HISTORY_ORDER = Sort.by(Sort.Order.desc("recordDate"), Sort.Order.asc("id"));

    private final HabitRecordService records;

    @GetMapping(HABIT_RECORDS)
    @Operation(summary = "Consulter l’historique paginé des réalisations",
            description = "Les bornes from et to sont inclusives. Les saisies récentes apparaissent d’abord.")
    @ApiResponse(responseCode = "200", description = "Page des réalisations", useReturnTypeSchema = true)
    public HabitRecordPageResponse getHistory(
            @Parameter(hidden = true) @AuthenticationPrincipal Client client,
            @PathVariable UUID habitId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return records.getHistory(client.getId(), habitId, from, to, PageRequest.of(page, size, HISTORY_ORDER));
    }

    @PostMapping(HABIT_RECORDS)
    @Operation(summary = "Enregistrer une réalisation datée",
            description = "Utiliser le même clientKey pour rejouer la saisie. Le fuseau IANA fourni détermine la date locale du jour.")
    @ApiResponse(responseCode = "201", description = "Réalisation enregistrée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Réalisation existante retournée après un rejeu identique",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Clé de rejeu utilisée pour une autre date ou quantité")
    public ResponseEntity<HabitRecordResponse> register(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                                        @PathVariable UUID habitId,
                                                        @Valid @RequestBody HabitRecordCreateRequest request) {
        var result = records.register(client.getId(), habitId, request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.record());
    }

    @PutMapping(RECORD)
    @Operation(summary = "Corriger la date et la quantité d’une réalisation",
            description = "L’identifiant et la clé de rejeu de la saisie sont conservés.")
    @ApiResponse(responseCode = "200", description = "Réalisation corrigée", useReturnTypeSchema = true)
    public HabitRecordResponse correct(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                       @PathVariable UUID recordId,
                                       @Valid @RequestBody HabitRecordUpdateRequest request) {
        return records.correct(client.getId(), recordId, request);
    }

    @DeleteMapping(RECORD)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une réalisation")
    @ApiResponse(responseCode = "204", description = "Réalisation supprimée")
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                       @PathVariable UUID recordId) {
        records.delete(client.getId(), recordId);
    }
}
