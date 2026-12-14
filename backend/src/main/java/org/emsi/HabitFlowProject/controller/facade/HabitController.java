package org.emsi.HabitFlowProject.controller.facade;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.ValidationException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.controller.dto.HabitPageResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitResponse;
import org.emsi.HabitFlowProject.controller.dto.HabitUpdateRequest;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.HabitState;
import org.emsi.HabitFlowProject.handller.ExceptionResponse;
import org.emsi.HabitFlowProject.service.facade.HabitService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/client/habits")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
@Tag(name = "Habitudes")
@SecurityRequirement(name = "BearerAuth")
@ApiResponse(responseCode = "400", description = "Paramètres ou corps invalides",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ExceptionResponse.class)))
@ApiResponse(responseCode = "401", description = "Session absente ou invalide", content = @Content)
@ApiResponse(responseCode = "403", description = "Rôle ou statut du compte interdit", content = @Content)
public class HabitController {
    private static final Set<String> SORT_FIELDS = Set.of("title", "startDate");

    private final HabitService habits;

    @GetMapping
    @Operation(summary = "Lister les habitudes du client connecté",
            description = "Les filtres se cumulent. Une recherche sans résultat renvoie une page vide.")
    @ApiResponse(responseCode = "200", description = "Page des habitudes du client", useReturnTypeSchema = true)
    public HabitPageResponse getAll(
            @Parameter(hidden = true) @AuthenticationPrincipal Client client,
            @Parameter(description = "Sous-chaîne du titre, sans distinction de casse")
            @RequestParam(required = false) String q,
            @Parameter(description = "Identifiant d’une catégorie")
            @RequestParam(required = false) @Positive Long categoryId,
            @Parameter(description = "État de l’habitude")
            @RequestParam(required = false) HabitState state,
            @Parameter(description = "Numéro de page, à partir de 0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Nombre d’habitudes par page, de 1 à 100")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Champ title ou startDate, suivi de asc ou desc. L’UUID départage les ex æquo.")
            @RequestParam(defaultValue = "title,asc") String sort
    ) {
        return habits.getAll(client.getId(), q, categoryId, state, PageRequest.of(page, size, parseSort(sort)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une habitude et sa cible initiale",
            description = "Les deux écritures sont atomiques. La cible commence à la date de début de l’habitude.")
    @ApiResponse(responseCode = "201", description = "Habitude et cible créées", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Catégorie inaccessible ou absente", content = @Content)
    public HabitResponse create(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                @Valid @RequestBody HabitCreateRequest request) {
        return habits.create(client.getId(), request);
    }

    @GetMapping("/{habitId}")
    @Operation(summary = "Lire une habitude et sa cible initiale disponible")
    @ApiResponse(responseCode = "200", description = "Détail de l’habitude", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Habitude inaccessible ou absente", content = @Content)
    public HabitResponse getById(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                 @PathVariable UUID habitId) {
        return habits.getById(client.getId(), habitId);
    }

    @PutMapping("/{habitId}")
    @Operation(summary = "Modifier le titre, la description ou la catégorie d’une habitude")
    @ApiResponse(responseCode = "200", description = "Habitude modifiée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Habitude ou catégorie inaccessible ou absente", content = @Content)
    public HabitResponse update(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                @PathVariable UUID habitId,
                                @Valid @RequestBody HabitUpdateRequest request) {
        return habits.update(client.getId(), habitId, request);
    }

    @DeleteMapping("/{habitId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer définitivement une habitude du client")
    @ApiResponse(responseCode = "204", description = "Habitude supprimée", content = @Content)
    @ApiResponse(responseCode = "404", description = "Habitude inaccessible ou absente", content = @Content)
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                       @PathVariable UUID habitId) {
        habits.delete(client.getId(), habitId);
    }

    private Sort parseSort(String value) {
        String[] sort = value.split(",", -1);
        if (sort.length > 2 || !SORT_FIELDS.contains(sort[0])) {
            throw new ValidationException("Le tri doit utiliser title ou startDate.");
        }
        Sort.Direction direction = sort.length == 1 ? Sort.Direction.ASC
                : Sort.Direction.fromOptionalString(sort[1])
                        .orElseThrow(() -> new ValidationException("Le sens du tri doit être asc ou desc."));
        return Sort.by(direction, sort[0]).and(Sort.by("id"));
    }
}
