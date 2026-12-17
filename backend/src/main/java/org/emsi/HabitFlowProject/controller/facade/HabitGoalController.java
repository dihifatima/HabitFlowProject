package org.emsi.HabitFlowProject.controller.facade;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.HabitGoalWriteRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitResponse.Goal;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.service.facade.HabitGoalService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/client")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
@Tag(name = "Objectifs")
@SecurityRequirement(name = "BearerAuth")
public class HabitGoalController {
    private static final String HABIT_GOALS = "/habits/{habitId}/goals";
    private static final String GOAL = "/goals/{goalId}";

    private final HabitGoalService goals;

    @GetMapping(HABIT_GOALS)
    @Operation(summary = "Lire les versions de cible par date de début")
    public List<Goal> getHistory(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                 @PathVariable UUID habitId) {
        return goals.getHistory(client.getId(), habitId);
    }

    @GetMapping(HABIT_GOALS + "/applicable")
    @Operation(summary = "Lire la cible applicable à une date civile")
    @ApiResponse(responseCode = "404", description = "Habitude inaccessible ou aucune cible pour cette date")
    public Goal getApplicable(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                              @PathVariable UUID habitId,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return goals.getApplicable(client.getId(), habitId, date);
    }

    @PostMapping(HABIT_GOALS)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Programmer une cible pour la prochaine journée ou semaine ISO",
            description = "La frontière de période est calculée dans le fuseau IANA fourni par le client.")
    @ApiResponse(responseCode = "409", description = "Une version future existe ou l’habitude est archivée")
    public Goal schedule(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                         @PathVariable UUID habitId,
                         @Valid @RequestBody HabitGoalWriteRequest request) {
        return goals.schedule(client.getId(), habitId, request);
    }

    @PutMapping(GOAL)
    @Operation(summary = "Modifier la quantité d’une cible programmée",
            description = "Seule une version future est modifiable. Sa date de début reste identique.")
    @ApiResponse(responseCode = "200", description = "Cible programmée modifiée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Cible inaccessible ou absente")
    @ApiResponse(responseCode = "409", description = "La cible n’est plus future ou l’habitude est archivée")
    public Goal updateScheduled(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                @PathVariable UUID goalId,
                                @Valid @RequestBody HabitGoalWriteRequest request) {
        return goals.updateScheduled(client.getId(), goalId, request);
    }

    @DeleteMapping(GOAL)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Annuler une cible future ou clôturer la cible courante à la prochaine période")
    @ApiResponse(responseCode = "204", description = "Annulation ou clôture enregistrée")
    @ApiResponse(responseCode = "404", description = "Cible inaccessible ou absente")
    @ApiResponse(responseCode = "409", description = "Cible historique ou habitude archivée")
    public void cancelOrClose(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                              @PathVariable UUID goalId,
                              @RequestParam String timeZone) {
        goals.cancelOrClose(client.getId(), goalId, timeZone);
    }
}
