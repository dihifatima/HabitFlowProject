package org.emsi.HabitFlowProject.controller.facade;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.VisibleCategoryResponse;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.handller.ExceptionResponse;
import org.emsi.HabitFlowProject.service.facade.CategoryService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/client/categories")
@PreAuthorize("hasAuthority('CLIENT')")
@RequiredArgsConstructor
@Tag(name = "Catégories personnelles")
@SecurityRequirement(name = "BearerAuth")
@ApiResponse(responseCode = "400", description = "Paramètres ou corps invalides",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ExceptionResponse.class)))
@ApiResponse(responseCode = "401", description = "Session absente ou invalide", content = @Content)
@ApiResponse(responseCode = "403", description = "Rôle ou statut du compte interdit", content = @Content)
public class ClientCategoryController {
    private final CategoryService categories;

    @GetMapping
    @Operation(summary = "Lister les catégories communes et personnelles visibles")
    @ApiResponse(responseCode = "200", description = "Catégories visibles avec leur périmètre", useReturnTypeSchema = true)
    public List<VisibleCategoryResponse> getAll(@Parameter(hidden = true) @AuthenticationPrincipal Client client) {
        return categories.getVisible(client.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une catégorie personnelle")
    @ApiResponse(responseCode = "201", description = "Catégorie créée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Nom déjà utilisé dans le périmètre personnel", content = @Content)
    public VisibleCategoryResponse create(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                          @Valid @RequestBody CategoryRequest request) {
        return categories.createPersonal(client.getId(), request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une catégorie personnelle du client")
    @ApiResponse(responseCode = "200", description = "Catégorie modifiée", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Catégorie personnelle inaccessible ou absente", content = @Content)
    @ApiResponse(responseCode = "409", description = "Nom déjà utilisé dans le périmètre personnel", content = @Content)
    public VisibleCategoryResponse update(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                                          @PathVariable @Positive Long id,
                                          @Valid @RequestBody CategoryRequest request) {
        return categories.updatePersonal(client.getId(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une catégorie personnelle sans habitude associée")
    @ApiResponse(responseCode = "204", description = "Catégorie supprimée", content = @Content)
    @ApiResponse(responseCode = "404", description = "Catégorie personnelle inaccessible ou absente", content = @Content)
    @ApiResponse(responseCode = "409", description = "Catégorie utilisée par au moins une habitude", content = @Content)
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal Client client,
                       @PathVariable @Positive Long id) {
        categories.deletePersonal(client.getId(), id);
    }
}
