package org.emsi.HabitFlowProject.facade;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.AdminClientResponse;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.controller.facade.AdminClientController;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.exception.ClientNotFoundException;
import org.emsi.HabitFlowProject.exception.ClientStatusException;
import org.emsi.HabitFlowProject.handller.GlobalExceptionHandler;
import org.emsi.HabitFlowProject.service.facade.AdminClientService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test "slice" sans contexte Spring (même approche que AuthenticationControllerTest).
 * Les règles @PreAuthorize ne sont pas appliquées en mode standalone : on vérifie donc
 * leur présence par réflexion (voir preAuthorize_requiresAdminAuthority).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminClientControllerTest {

    private final ObjectMapper json = new ObjectMapper();

    @Mock
    private AdminClientService adminClientService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AdminClientController(adminClientService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private AdminClientResponse response(long id, String email, ClientStatus status) {
        return AdminClientResponse.builder()
                .id(id).firstname("Fatima").lastname("Dihi").email(email).enabled(true).status(status).build();
    }

    // ---------- GET /api/admin/clients ----------

    @Test
    void getClients_withoutParams_usesDefaults() throws Exception {
        when(adminClientService.getClients(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0));

        mockMvc.perform(get("/api/admin/clients"))
                .andExpect(status().isOk());

        verify(adminClientService).getClients(isNull(), isNull(), eq(0), eq(10));
    }

    @Test
    void getClients_withFilters_forwardsThemAndReturnsThePage() throws Exception {
        when(adminClientService.getClients(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(
                        List.of(response(1L, "fatima@emsi.ma", ClientStatus.BLOCKED)), 2, 5, 11, 3));

        mockMvc.perform(get("/api/admin/clients")
                        .param("status", "BLOCKED").param("search", "fat")
                        .param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content[0].email").value("fatima@emsi.ma"))
                .andExpect(jsonPath("$.content[0].status").value("BLOCKED"));

        verify(adminClientService).getClients(ClientStatus.BLOCKED, "fat", 2, 5);
    }

    // ---------- PATCH /api/admin/clients/{id}/block ----------

    @Test
    void block_withReason_forwardsReason() throws Exception {
        when(adminClientService.blockClient(5L, "spam")).thenReturn(new MessageResponse("Client blocked successfully"));

        mockMvc.perform(patch("/api/admin/clients/5/block").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reason", "spam"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Client blocked successfully"));

        verify(adminClientService).blockClient(5L, "spam");
    }

    @Test
    void block_withoutBody_blocksWithNullReason() throws Exception {
        when(adminClientService.blockClient(5L, null)).thenReturn(new MessageResponse("Client blocked successfully"));

        mockMvc.perform(patch("/api/admin/clients/5/block"))
                .andExpect(status().isOk());

        verify(adminClientService).blockClient(5L, null);
    }

    @Test
    void block_reasonLongerThan255_returns400AndDoesNotCallService() throws Exception {
        mockMvc.perform(patch("/api/admin/clients/5/block").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reason", "x".repeat(256)))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(adminClientService);
    }

    @Test
    void block_clientAlreadyBlocked_returns409() throws Exception {
        when(adminClientService.blockClient(anyLong(), any()))
                .thenThrow(new ClientStatusException("Client is already blocked"));

        mockMvc.perform(patch("/api/admin/clients/5/block"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_CLIENT_STATUS"))
                .andExpect(jsonPath("$.message").value("Client is already blocked"));
    }

    @Test
    void block_unknownClient_returns404() throws Exception {
        when(adminClientService.blockClient(anyLong(), any())).thenThrow(new ClientNotFoundException(99L));

        mockMvc.perform(patch("/api/admin/clients/99/block"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CLIENT_NOT_FOUND"));
    }

    // ---------- PATCH /api/admin/clients/{id}/unblock ----------

    @Test
    void unblock_returnsServiceMessage() throws Exception {
        when(adminClientService.unblockClient(5L)).thenReturn(new MessageResponse("Client unblocked successfully"));

        mockMvc.perform(patch("/api/admin/clients/5/unblock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Client unblocked successfully"));
    }

    @Test
    void unblock_clientNotBlocked_returns409() throws Exception {
        when(adminClientService.unblockClient(anyLong())).thenThrow(new ClientStatusException("Client is not blocked"));

        mockMvc.perform(patch("/api/admin/clients/5/unblock"))
                .andExpect(status().isConflict());
    }

    // ---------- DELETE /api/admin/clients/{id} (archivage) ----------

    @Test
    void archive_returnsServiceMessage() throws Exception {
        when(adminClientService.archiveClient(5L)).thenReturn(new MessageResponse("Client archived successfully"));

        mockMvc.perform(delete("/api/admin/clients/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Client archived successfully"));

        verify(adminClientService).archiveClient(5L);
    }

    @Test
    void archive_unknownClient_returns404() throws Exception {
        when(adminClientService.archiveClient(anyLong())).thenThrow(new ClientNotFoundException(99L));

        mockMvc.perform(delete("/api/admin/clients/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Client not found with id 99"));
    }

    // ---------- Sécurité ----------

    @Test
    void preAuthorize_requiresAdminAuthority() {
        PreAuthorize annotation = AdminClientController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasAuthority('ADMIN')");
    }
}
