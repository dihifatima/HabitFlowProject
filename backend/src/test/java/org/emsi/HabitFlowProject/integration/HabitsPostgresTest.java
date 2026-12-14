package org.emsi.HabitFlowProject.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.security.JwtService;
import org.emsi.HabitFlowProject.service.facade.HabitService;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.admin.email=admin-recette@habitflow.test")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class HabitsPostgresTest {
    private static final String HABITS = "/api/client/habits";
    private static final String CATEGORIES = "/api/client/categories";
    private static final String ADMIN_CATEGORIES = "/api/admin/categories";
    private static final String PUBLIC_CATALOG = "/api/categories";
    private static final LocalDate START = LocalDate.of(2026, 11, 20);

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15")
            .withDatabaseName("habitflow_tests");

    @DynamicPropertySource
    static void useIsolatedPostgres(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.flyway.baseline-on-migrate", () -> false);
    }

    @Autowired private MockMvc mvc;
    @Autowired private TestRestTemplate http;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate database;
    @Autowired private ClientRepo clients;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private JwtService jwt;
    @Autowired private HabitService habitService;

    @Value("${app.admin.email}")
    private String adminEmail;

    private Client owner;
    private Client other;
    private String ownerAccess;
    private String otherAccess;
    private long commonId;

    @BeforeEach
    void createClientsAndFindTheSeededCategory() {
        Role clientRole = roles.findByName("CLIENT").orElseGet(() ->
                roles.save(Role.builder().name("CLIENT").build()));
        owner = createClient(clientRole);
        other = createClient(clientRole);
        ownerAccess = jwt.generateAccessToken(owner);
        otherAccess = jwt.generateAccessToken(other);
        commonId = database.queryForObject("select id from category where owner_id is null and name = 'Lecture'",
                Long.class);
    }

    @Test
    void createsAndReadsAnActualHabitAndTargetOverHttp() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(ownerAccess);
        headers.setContentType(APPLICATION_JSON);

        ResponseEntity<JsonNode> created = http.postForEntity(HABITS,
                new HttpEntity<>(habitRequest("Lire", commonId), headers), JsonNode.class);

        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode body = created.getBody();
        assertThat(body).isNotNull();
        UUID id = UUID.fromString(body.path("id").asText());
        UUID targetId = UUID.fromString(body.path("initialGoal").path("id").asText());
        assertThat(body.path("category").path("id").asLong()).isEqualTo(commonId);
        assertThat(body.path("category").path("scope").asText()).isEqualTo("COMMON");
        assertThat(body.path("initialGoal").path("target").decimalValue()).isEqualByComparingTo("20");
        assertThat(body.path("initialGoal").path("validFrom").asText()).isEqualTo(START.toString());
        assertThat(body.path("initialGoal").path("validUntil").isNull()).isTrue();
        assertThat(body.has("ownerId")).isFalse();
        assertThat(body.has("progress")).isFalse();

        assertThat(database.queryForObject("select owner_id from habit where id = ?", Long.class, id))
                .isEqualTo(owner.getId());
        assertThat(database.queryForObject("select target from habit_goal where id = ? and habit_id = ?",
                BigDecimal.class, targetId, id)).isEqualByComparingTo("20");
        assertThat(jsonBody(get(HABITS + "/{id}", id), ownerAccess)).isEqualTo(body);
    }

    @Test
    void startsTheWeeklyTargetOnAnAllowedFutureStartDate() throws Exception {
        LocalDate futureDate = LocalDate.now().plusWeeks(2);
        var payload = new HabitCreateRequest("Marcher", null, commonId, "min",
                HabitFrequency.WEEKLY, futureDate, new BigDecimal("35.125"));

        send(post(HABITS), ownerAccess, payload)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startDate").value(futureDate.toString()))
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andExpect(jsonPath("$.initialGoal.validFrom").value(futureDate.toString()))
                .andExpect(jsonPath("$.initialGoal.target").value(35.125));
    }

    @Test
    void rejectsInvalidJsonUnknownFieldsAndInvalidTargets() throws Exception {
        var invalid = new HabitCreateRequest("Lire", null, commonId, "pages", HabitFrequency.DAILY,
                START, new BigDecimal("0.0011"));

        send(post(HABITS), ownerAccess, invalid)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors[0]").exists());

        mvc.perform(post(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                        .contentType(APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors[0]").exists());

        ObjectNode withOwner = json.valueToTree(habitRequest("Lire", commonId));
        withOwner.put("ownerId", other.getId());
        send(post(HABITS), ownerAccess, withOwner).andExpect(status().isBadRequest());

        ObjectNode numericFrequency = json.valueToTree(habitRequest("Lire", commonId));
        numericFrequency.put("frequency", 1);
        send(post(HABITS), ownerAccess, numericFrequency).andExpect(status().isBadRequest());
        assertThat(ownedHabitCount()).isZero();
    }

    @Test
    void rollsBackTheHabitWhenPostgresRejectsTheTarget() {
        var rejectedByDatabase = new HabitCreateRequest("Lire", null, commonId, "pages",
                HabitFrequency.DAILY, START, new BigDecimal("-1"));

        assertThatThrownBy(() -> habitService.create(owner.getId(), rejectedByDatabase))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(ownedHabitCount()).isZero();
        assertThat(database.queryForObject("""
                select count(*) from habit_goal goal join habit h on h.id = goal.habit_id
                where h.owner_id = ?
                """, Integer.class, owner.getId())).isZero();
    }

    @Test
    void searchesAndPaginatesOnlyOwnerRowsWithStableTies() throws Exception {
        long categoryId = createPersonalCategory(ownerAccess, "Lecture");
        UUID first = createHabit(ownerAccess, "Lire", categoryId);
        UUID second = createHabit(ownerAccess, "Lire", categoryId);
        UUID archived = createHabit(ownerAccess, "Lire un roman", categoryId);
        database.update("update habit set archived_on = start_date where id = ?", archived);
        createHabit(ownerAccess, "Lire autre chose", commonId);
        createHabit(otherAccess, "Lire", commonId);

        var expectedOrder = List.of(first.toString(), second.toString()).stream().sorted().toList();
        for (int page = 0; page < expectedOrder.size(); page++) {
            mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                            .param("q", "LiRe").param("categoryId", Long.toString(categoryId))
                            .param("state", "ACTIVE").param("page", Integer.toString(page))
                            .param("size", "1").param("sort", "title,desc"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].id").value(expectedOrder.get(page)))
                    .andExpect(jsonPath("$.totalElements").value(2))
                    .andExpect(jsonPath("$.totalPages").value(2))
                    .andExpect(jsonPath("$.page").value(page))
                    .andExpect(jsonPath("$.size").value(1));
        }

        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                        .param("state", "ARCHIVED").param("sort", "startDate,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(archived.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAccess)
                        .param("categoryId", Long.toString(categoryId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        UUID literalMatch = createHabit(ownerAccess, "Complété à 50%_minimum", commonId);
        createHabit(ownerAccess, "Complété à 50 environ", commonId);
        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess).param("q", "%_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(literalMatch.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void emptyResultsAndInvalidQueryParametersHaveDocumentedResponses() throws Exception {
        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalPages").value(0));

        for (var invalid : Map.of("size", "101", "page", "-1", "sort", "category",
                "state", "UNKNOWN", "categoryId", "0").entrySet()) {
            mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                            .param(invalid.getKey(), invalid.getValue()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors[0]").exists());
        }
        mvc.perform(get(HABITS + "/not-a-uuid").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isBadRequest());
    }

    @Test
    void modifiesOnlyMutableFieldsAndRejectsAChangeToImmutableFields() throws Exception {
        UUID id = createHabit(ownerAccess, "Lire", commonId);
        long categoryId = createPersonalCategory(ownerAccess, "Développement");

        send(put(HABITS + "/{id}", id), ownerAccess,
                Map.of("title", "Lire un chapitre", "description", "Le soir", "categoryId", categoryId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Lire un chapitre"))
                .andExpect(jsonPath("$.description").value("Le soir"))
                .andExpect(jsonPath("$.category.id").value(categoryId))
                .andExpect(jsonPath("$.startDate").value(START.toString()))
                .andExpect(jsonPath("$.frequency").value("DAILY"))
                .andExpect(jsonPath("$.unit").value("pages"));

        for (var forbidden : Map.of("unit", "minutes", "startDate", "2026-12-01",
                "frequency", "WEEKLY", "ownerId", other.getId()).entrySet()) {
            var payload = json.createObjectNode().put("title", "Ne doit pas être enregistré")
                    .put("categoryId", categoryId);
            payload.set(forbidden.getKey(), json.valueToTree(forbidden.getValue()));
            send(put(HABITS + "/{id}", id), ownerAccess, payload).andExpect(status().isBadRequest());
        }
        assertThat(jsonBody(get(HABITS + "/{id}", id), ownerAccess).path("title").asText())
                .isEqualTo("Lire un chapitre");
    }

    @Test
    void anotherClientCannotReadUpdateDeleteOrAssignAnUnsharedCategory() throws Exception {
        long personal = createPersonalCategory(ownerAccess, "Routine privée");
        UUID id = createHabit(ownerAccess, "Habitude privée", personal);

        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAccess))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(HABITS + "/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAccess))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("HABIT_NOT_FOUND"));
        send(put(HABITS + "/{id}", id), otherAccess, Map.of("title", "Autre", "categoryId", commonId))
                .andExpect(status().isNotFound());
        mvc.perform(delete(HABITS + "/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAccess))
                .andExpect(status().isNotFound());
        send(post(HABITS), otherAccess, habitRequest("Autre", personal))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("CATEGORY_NOT_FOUND"));
        assertThat(ownedHabitCount()).isEqualTo(1);
    }

    @Test
    void deletionRemovesTheHabitAndItsGoalWithinTheSameTransaction() throws Exception {
        UUID id = createHabit(ownerAccess, "Lire", commonId);
        database.update("update habit_goal set valid_until = ? where habit_id = ?", START.plusDays(1), id);
        database.update("insert into habit_goal (habit_id, target, valid_from) values (?, 30, ?)",
                id, START.plusDays(1));

        mvc.perform(delete(HABITS + "/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get(HABITS + "/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNotFound());
        assertThat(ownedHabitCount()).isZero();
        assertThat(database.queryForObject("select count(*) from habit_goal where habit_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void rejectsMissingSessionsAndAdministrativeAccessToPrivateRoutes() throws Exception {
        mvc.perform(get(HABITS)).andExpect(status().isUnauthorized());
        mvc.perform(get(CATEGORIES)).andExpect(status().isUnauthorized());
        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess()))
                .andExpect(status().isForbidden());
        mvc.perform(get(CATEGORIES).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess()))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(value = ClientStatus.class, names = {"BLOCKED", "ARCHIVED"})
    void deniesTokensIssuedBeforeAnAdministrativeStatusChange(ClientStatus status) throws Exception {
        owner.setStatus(status);
        clients.saveAndFlush(owner);

        mvc.perform(get(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isForbidden());
        mvc.perform(get(CATEGORIES).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isForbidden());
    }

    @Test
    void deniesTokensIssuedBeforeAccountDeactivationEvenBeforeBodyValidation() throws Exception {
        owner.setEnabled(false);
        clients.saveAndFlush(owner);

        mvc.perform(post(HABITS).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                        .contentType(APPLICATION_JSON).content("{invalid"))
                .andExpect(status().isForbidden());
        mvc.perform(get(CATEGORIES).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isForbidden());
    }

    @Test
    void protectsCategoryScopesAndPreservesTheExistingCommonCatalogAndAdminApi() throws Exception {
        long personal = createPersonalCategory(ownerAccess, "  Lecture  ");
        long otherPersonal = createPersonalCategory(otherAccess, "Lecture");
        assertThat(personal).isNotEqualTo(otherPersonal);
        send(post(CATEGORIES), ownerAccess, Map.of("name", "lecture"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CATEGORY_ALREADY_EXISTS"));

        String adminAccess = adminAccess();
        assertThat(listContains(CATEGORIES, ownerAccess, personal)).isTrue();
        assertThat(listContains(CATEGORIES, ownerAccess, commonId)).isTrue();
        assertThat(listContains(CATEGORIES, ownerAccess, otherPersonal)).isFalse();
        assertThat(listContains(PUBLIC_CATALOG, ownerAccess, personal)).isFalse();
        assertThat(listContains(ADMIN_CATEGORIES, adminAccess, personal)).isFalse();
        mvc.perform(get(ADMIN_CATEGORIES + "/{id}", personal).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isNotFound());
        send(put(CATEGORIES + "/{id}", personal), otherAccess, Map.of("name", "Privée"))
                .andExpect(status().isNotFound());
        send(put(CATEGORIES + "/{id}", commonId), ownerAccess, Map.of("name", "Commune"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(CATEGORIES + "/{id}", personal).header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAccess))
                .andExpect(status().isNotFound());
        mvc.perform(delete(CATEGORIES + "/{id}", commonId).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNotFound());

        send(put(CATEGORIES + "/{id}", personal), ownerAccess, Map.of("name", "Lectures", "icon", "book"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope").value("PERSONAL"))
                .andExpect(jsonPath("$.name").value("Lectures"));
        mvc.perform(delete(CATEGORIES + "/{id}", personal).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(listContains(CATEGORIES, ownerAccess, personal)).isFalse();

        MvcResult adminCreated = send(post(ADMIN_CATEGORIES), adminAccess, Map.of("name", "Catalogue de recette"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.scope").doesNotExist()).andReturn();
        long adminId = read(adminCreated).path("id").asLong();
        send(put(ADMIN_CATEGORIES + "/{id}", adminId), adminAccess, Map.of("name", "Catalogue modifié"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Catalogue modifié"));
        mvc.perform(delete(ADMIN_CATEGORIES + "/{id}", adminId).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Category deleted successfully"));
        mvc.perform(get("/api/admin/clients").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isOk());
        mvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(owner.getId()));
    }

    @Test
    void restrictsDeletionWhileACommonOrPersonalCategoryIsReferenced() throws Exception {
        long personal = createPersonalCategory(ownerAccess, "Associée");
        String adminAccess = adminAccess();
        long common = read(send(post(ADMIN_CATEGORIES), adminAccess, Map.of("name", "Partagée et utilisée"))
                .andExpect(status().isCreated()).andReturn()).path("id").asLong();
        UUID privateHabit = createHabit(ownerAccess, "Lire", personal);
        UUID commonHabit = createHabit(ownerAccess, "Relire", common);

        mvc.perform(delete(CATEGORIES + "/{id}", personal).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CATEGORY_IN_USE"));
        mvc.perform(delete(ADMIN_CATEGORIES + "/{id}", common).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CATEGORY_IN_USE"));
        assertThatThrownBy(() -> database.update("delete from category where id = ?", personal))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> database.update("delete from category where id = ?", common))
                .isInstanceOf(DataIntegrityViolationException.class);

        mvc.perform(delete(HABITS + "/{id}", privateHabit).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNoContent());
        mvc.perform(delete(HABITS + "/{id}", commonHabit).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNoContent());
        mvc.perform(delete(CATEGORIES + "/{id}", personal).header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isNoContent());
        mvc.perform(delete(ADMIN_CATEGORIES + "/{id}", common).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isOk());
    }

    @Test
    void handlesConcurrentCategoryCreationWithoutLeakingASqlError() throws Exception {
        var startTogether = new CountDownLatch(1);
        Callable<Integer> create = () -> {
            startTogether.await();
            return send(post(CATEGORIES), ownerAccess, Map.of("name", "Création simultanée"))
                    .andReturn().getResponse().getStatus();
        };

        try (var requests = Executors.newFixedThreadPool(2)) {
            var first = requests.submit(create);
            var second = requests.submit(create);
            startTogether.countDown();
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
        }

        assertThat(database.queryForObject("select count(*) from category where owner_id = ? and name = ?",
                Integer.class, owner.getId(), "Création simultanée")).isEqualTo(1);
    }

    @Test
    void preventsOverlappingGoalIntervalsInPostgres() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Lecture", commonId);
        assertThatThrownBy(() -> database.update(
                "insert into habit_goal (habit_id, target, valid_from) values (?, 10, ?)",
                habitId, START.plusDays(1))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void migratesFromEmptyAndUpgradesV3WithItsFourExistingCategories() {
        assertThat(database.queryForObject("show server_version_num", Integer.class))
                .isBetween(150000, 159999);
        assertThat(database.queryForObject("select version from flyway_schema_history where version = '4' and success",
                String.class)).isEqualTo("4");

        database.execute("create database habitflow_upgrade");
        String upgradeUrl = POSTGRES.getJdbcUrl().replace("/habitflow_tests", "/habitflow_upgrade");
        var upgrade = new DriverManagerDataSource(upgradeUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(upgrade).target("3").load().migrate();
        var upgradedDatabase = new JdbcTemplate(upgrade);
        var before = upgradedDatabase.queryForList("select id, name, icon from category order by id");
        assertThat(before).hasSize(4);

        Flyway.configure().dataSource(upgrade).load().migrate();

        assertThat(upgradedDatabase.queryForList("select id, name, icon from category order by id"))
                .containsExactlyElementsOf(before);
        assertThat(upgradedDatabase.queryForObject("select count(*) from category where owner_id is null",
                Integer.class)).isEqualTo(4);
        assertThat(upgradedDatabase.queryForObject("select count(*) from habit_goal", Integer.class)).isZero();
    }

    @Test
    void documentsBothPrivateResourcesWithoutPublishingThePrincipal() throws Exception {
        mvc.perform(get("/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/client/habits'].get.parameters.length()").value(6))
                .andExpect(jsonPath("$.paths['/api/client/habits'].post.responses['201'].content").exists())
                .andExpect(jsonPath("$.paths['/api/client/habits/{habitId}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/client/categories/{id}'].delete.responses['409']").exists());
    }

    private Client createClient(Role role) {
        return clients.saveAndFlush(Client.builder().firstname("Client").lastname("Recette")
                .email(UUID.randomUUID() + "@habitflow.test").enabled(true).roles(List.of(role)).build());
    }

    private String adminAccess() {
        return jwt.generateAccessToken(users.findByEmail(adminEmail).orElseThrow());
    }

    private HabitCreateRequest habitRequest(String title, long categoryId) {
        return new HabitCreateRequest(title, null, categoryId, "pages", HabitFrequency.DAILY, START,
                new BigDecimal("20.000"));
    }

    private UUID createHabit(String access, String title, long categoryId) throws Exception {
        return UUID.fromString(read(send(post(HABITS), access, habitRequest(title, categoryId))
                .andExpect(status().isCreated()).andReturn()).path("id").asText());
    }

    private long createPersonalCategory(String access, String name) throws Exception {
        return read(send(post(CATEGORIES), access, Map.of("name", name))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.scope").value("PERSONAL"))
                .andReturn()).path("id").asLong();
    }

    private boolean listContains(String route, String access, long id) throws Exception {
        for (JsonNode item : jsonBody(get(route), access)) {
            if (item.path("id").asLong() == id) {
                return true;
            }
        }
        return false;
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String access, Object body) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
                .contentType(APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private JsonNode jsonBody(MockHttpServletRequestBuilder request, String access) throws Exception {
        return read(mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isOk()).andReturn());
    }

    private JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private Integer ownedHabitCount() {
        return database.queryForObject("select count(*) from habit where owner_id = ?", Integer.class, owner.getId());
    }
}
