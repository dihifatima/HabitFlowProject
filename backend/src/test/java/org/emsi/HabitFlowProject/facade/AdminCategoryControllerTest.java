package org.emsi.HabitFlowProject.facade;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.CategoryRequest;
import org.emsi.HabitFlowProject.controller.dto.CategoryResponse;
import org.emsi.HabitFlowProject.controller.facade.AdminCategoryController;
import org.emsi.HabitFlowProject.controller.facade.CategoryController;
import org.emsi.HabitFlowProject.exception.CategoryAlreadyExistsException;
import org.emsi.HabitFlowProject.exception.CategoryNotFoundException;
import org.emsi.HabitFlowProject.handller.GlobalExceptionHandler;
import org.emsi.HabitFlowProject.service.facade.CategoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Couvre AdminCategoryController (CRUD admin) et CategoryController (lecture seule pour les clients).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminCategoryControllerTest {

    private final ObjectMapper json = new ObjectMapper();

    @Mock
    private CategoryService categoryService;

    private MockMvc adminMvc;
    private MockMvc clientMvc;

    @BeforeEach
    void setUp() {
        adminMvc = MockMvcBuilders
                .standaloneSetup(new AdminCategoryController(categoryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        clientMvc = MockMvcBuilders
                .standaloneSetup(new CategoryController(categoryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String body(String name, String icon) throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", name);
        map.put("icon", icon);
        return json.writeValueAsString(map);
    }

    // ---------- GET /api/admin/categories ----------

    @Test
    void getAll_returnsTheCategories() throws Exception {
        when(categoryService.getAll()).thenReturn(List.of(
                new CategoryResponse(1L, "Sport", "dumbbell"), new CategoryResponse(2L, "Santé", null)));

        adminMvc.perform(get("/api/admin/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Sport"))
                .andExpect(jsonPath("$[1].id").value(2));
    }

    // ---------- GET /api/admin/categories/{id} ----------

    @Test
    void getById_existing_returnsIt() throws Exception {
        when(categoryService.getById(1L)).thenReturn(new CategoryResponse(1L, "Sport", "dumbbell"));

        adminMvc.perform(get("/api/admin/categories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icon").value("dumbbell"));
    }

    @Test
    void getById_unknown_returns404WithErrorCode() throws Exception {
        when(categoryService.getById(99L)).thenThrow(new CategoryNotFoundException(99L));

        adminMvc.perform(get("/api/admin/categories/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CATEGORY_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Category not found with id 99"));
    }

    // ---------- POST /api/admin/categories ----------

    @Test
    void create_validBody_returns201AndForwardsTheRequest() throws Exception {
        when(categoryService.create(any(CategoryRequest.class)))
                .thenReturn(new CategoryResponse(10L, "Sport", "dumbbell"));

        adminMvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sport", "dumbbell")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.name").value("Sport"));

        ArgumentCaptor<CategoryRequest> captor = ArgumentCaptor.forClass(CategoryRequest.class);
        verify(categoryService).create(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new CategoryRequest("Sport", "dumbbell"));
    }

    @Test
    void create_blankName_returns400WithValidationMessageAndDoesNotCallService() throws Exception {
        adminMvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                        .content(body("   ", "dumbbell")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors", hasItem("Le nom est obligatoire")));

        verifyNoInteractions(categoryService);
    }

    @Test
    void create_nameLongerThan100_returns400() throws Exception {
        adminMvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                        .content(body("x".repeat(101), null)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(categoryService);
    }

    @Test
    void create_iconLongerThan50_returns400() throws Exception {
        adminMvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sport", "i".repeat(51))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(categoryService);
    }

    @Test
    void create_duplicate_returns409() throws Exception {
        when(categoryService.create(any())).thenThrow(new CategoryAlreadyExistsException("Sport"));

        adminMvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sport", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CATEGORY_ALREADY_EXISTS"));
    }

    // ---------- PUT /api/admin/categories/{id} ----------

    @Test
    void update_validBody_returns200() throws Exception {
        when(categoryService.update(anyLong(), any(CategoryRequest.class)))
                .thenReturn(new CategoryResponse(1L, "Fitness", "run"));

        adminMvc.perform(put("/api/admin/categories/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("Fitness", "run")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fitness"));

        verify(categoryService).update(1L, new CategoryRequest("Fitness", "run"));
    }

    @Test
    void update_blankName_returns400() throws Exception {
        adminMvc.perform(put("/api/admin/categories/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("", null)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(categoryService);
    }

    @Test
    void update_unknown_returns404() throws Exception {
        when(categoryService.update(anyLong(), any())).thenThrow(new CategoryNotFoundException(99L));

        adminMvc.perform(put("/api/admin/categories/99").contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sport", null)))
                .andExpect(status().isNotFound());
    }

    // ---------- DELETE /api/admin/categories/{id} ----------

    @Test
    void delete_existing_returnsMessage() throws Exception {
        when(categoryService.delete(1L)).thenReturn(new MessageResponse("Category deleted successfully"));

        adminMvc.perform(delete("/api/admin/categories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Category deleted successfully"));
    }

    @Test
    void delete_unknown_returns404() throws Exception {
        when(categoryService.delete(99L)).thenThrow(new CategoryNotFoundException(99L));

        adminMvc.perform(delete("/api/admin/categories/99"))
                .andExpect(status().isNotFound());
    }

    // ---------- GET /api/categories (client) ----------

    @Test
    void clientEndpoint_getAll_returnsTheCategories() throws Exception {
        when(categoryService.getAll()).thenReturn(List.of(new CategoryResponse(1L, "Sport", "dumbbell")));

        clientMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Sport"));
    }

    // ---------- Sécurité ----------

    @Test
    void preAuthorize_adminControllerRequiresAdmin_clientControllerAllowsAdminAndClient() {
        PreAuthorize admin = AdminCategoryController.class.getAnnotation(PreAuthorize.class);
        PreAuthorize client = CategoryController.class.getAnnotation(PreAuthorize.class);

        assertThat(admin).isNotNull();
        assertThat(admin.value()).isEqualTo("hasAuthority('ADMIN')");
        assertThat(client).isNotNull();
        assertThat(client.value()).isEqualTo("hasAnyAuthority('ADMIN', 'CLIENT')");
    }
}
