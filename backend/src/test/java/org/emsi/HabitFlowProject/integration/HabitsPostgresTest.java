package org.emsi.HabitFlowProject.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.emsi.HabitFlowProject.controller.dto.HabitCreateRequest;
import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.entity.Notification;
import org.emsi.HabitFlowProject.entity.NotificationPushToken;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;
import org.emsi.HabitFlowProject.enumeration.HabitFrequency;
import org.emsi.HabitFlowProject.repo.ClientRepo;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.emsi.HabitFlowProject.security.JwtService;
import org.emsi.HabitFlowProject.service.facade.HabitService;
import org.emsi.HabitFlowProject.user.Token;
import org.emsi.HabitFlowProject.user.UserRepository;
import org.flywaydb.core.Flyway;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.admin.email=admin-recette@habitflow.test", "app.cors.allowed-origins=https://app.habitflow.test"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class HabitsPostgresTest {
    private static final String HABITS = "/api/client/habits";
    private static final String GOALS = HABITS + "/{id}/goals";
    private static final String APPLICABLE_GOAL = GOALS + "/applicable";
    private static final String GOAL_VERSION = "/api/client/goals/{goalId}";
    private static final String GOAL_TIME_ZONE = "Africa/Casablanca";
    private static final String RECORDS = HABITS + "/{id}/records";
    private static final String RECORD = "/api/client/records/{recordId}";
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
    @Autowired private EntityManager entities;
    @MockBean private JavaMailSender mail;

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
    void acceptsFlutterWebPreflightAndRejectsUnlistedOriginsAndHeaders() throws Exception {
        for (String origin : List.of("http://localhost:50896", "https://app.habitflow.test")) {
            mvc.perform(options(RECORD, UUID.randomUUID())
                            .header(HttpHeaders.ORIGIN, origin)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        }
        mvc.perform(options("/api/admin/clients/{id}/block", owner.getId())
                        .header(HttpHeaders.ORIGIN, "https://app.habitflow.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH"))
                .andExpect(status().isOk());
        mvc.perform(options("/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "https://app.habitflow.test.example.org")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        mvc.perform(options("/auth/google")
                        .header(HttpHeaders.ORIGIN, "https://app.habitflow.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "x-unapproved"))
                .andExpect(status().isForbidden());
    }

    @Test
    void requiresExplicitBearerForWritesAndKeepsCsrfOutsideTheStatelessRoutes() throws Exception {
        var payload = json.writeValueAsString(habitRequest("Sans identité implicite", commonId));
        mvc.perform(post(HABITS).contentType(APPLICATION_JSON).content(payload)
                        .cookie(new Cookie("access_token", ownerAccess), new Cookie("JSESSIONID", ownerAccess)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(HABITS).contentType(APPLICATION_JSON).content(payload)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.generateRefreshToken(owner)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(HABITS).contentType(APPLICATION_JSON).content(payload)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                        .header(HttpHeaders.ORIGIN, "https://untrusted.habitflow.test"))
                .andExpect(status().isForbidden());
        mvc.perform(post(HABITS).contentType(APPLICATION_JSON).content(payload)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess)
                        .header(HttpHeaders.ORIGIN, "https://app.habitflow.test"))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mvc.perform(post("/unmapped-write").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/client/habits/{id}/future-write", 1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerAccess))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/webhooks/github/test").contentType(APPLICATION_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(post("/auth/google").contentType(APPLICATION_JSON).content("{\"idToken\":\"invalid\"}"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"text/plain", "application/x-www-form-urlencoded", "multipart/form-data",
            "application/*", "invalid"})
    void rejectsNonJsonRequestsToPublicAuthentication(String contentType) throws Exception {
        var request = post("/auth/login").content("{}");
        if (contentType != null) {
            request.header(HttpHeaders.CONTENT_TYPE, contentType);
        }
        mvc.perform(request).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json;charset=UTF-8", "application/vnd.habitflow+json"})
    void acceptsExplicitJsonCredentialsIndependentOfCsrfToken(String contentType) throws Exception {
        mvc.perform(post("/auth/login").contentType(contentType).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.validationErrors").exists());
    }

    @Test
    void authenticatesActivatesRotatesAndResetsWithPostgresAndNoCsrfToken() throws Exception {
        when(mail.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        String email = UUID.randomUUID() + "@habitflow.test";
        String firstPassword = "initial-test-password";
        register(email, firstPassword).andExpect(status().isAccepted());
        login(email, firstPassword).andExpect(status().isUnauthorized());

        String activation = latestCode(email);
        assertThat(activation).matches("[0-9]{6}");
        mvc.perform(get("/auth/activate-account").param("token", activation)).andExpect(status().isOk());
        JsonNode signedIn = read(login(email, firstPassword).andExpect(status().isOk()).andReturn());
        send(get("/auth/me"), signedIn.path("accessToken").asText(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        String originalRefresh = signedIn.path("refreshToken").asText();
        var rotated = read(publicPost("/auth/refresh", Map.of("refreshToken", originalRefresh))
                .andExpect(status().isOk()).andReturn());
        publicPost("/auth/refresh", Map.of("refreshToken", originalRefresh))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.businessErrorCode").value(308));
        publicPost("/auth/refresh", Map.of("refreshToken", rotated.path("refreshToken").asText()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.businessErrorCode").value(308));

        String newPassword = "replacement-test-password";
        publicPost("/auth/forgot-password", Map.of("email", email)).andExpect(status().isOk());
        String resetCode = latestCode(email);
        publicPost("/auth/reset-password", Map.of("token", resetCode, "newPassword", newPassword))
                .andExpect(status().isOk());
        login(email, firstPassword).andExpect(status().isUnauthorized());
        login(email, newPassword).andExpect(status().isOk());
    }

    @Test
    void checkedMailFailureRollsBackRegistrationAndKeepsExistingAccountOnActivationRetry() throws Exception {
        when(mail.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        String first = UUID.randomUUID() + "@habitflow.test";
        register(first, "integration-test-password").andExpect(status().isAccepted());
        String expiredCode = latestCode(first);
        database.update("update token set expired_at = '2000-01-01' where token = ?", expiredCode);
        mvc.perform(get("/auth/activate-account").param("token", expiredCode))
                .andExpect(jsonPath("$.businessErrorCode").value(307));
        assertThat(database.queryForObject("select count(*) from token where user_id = "
                + "(select id from _user where email = ?)", Integer.class, first)).isEqualTo(2);

        doThrow(new MailSendException("SMTP test failure")).when(mail).send(any(MimeMessage.class));
        mvc.perform(get("/auth/activate-account").param("token", expiredCode))
                .andExpect(status().isInternalServerError());
        assertThat(users.findByEmail(first)).isPresent();
        assertThat(database.queryForObject("select count(*) from token where user_id = "
                + "(select id from _user where email = ?)", Integer.class, first)).isEqualTo(2);
        String second = UUID.randomUUID() + "@habitflow.test";
        register(second, "integration-test-password").andExpect(status().isInternalServerError());
        assertThat(users.findByEmail(second)).isEmpty();
    }

    @Test
    @Transactional
    void marksOnlyTheOwnersNotificationAsReadWithAnExplicitBearer() throws Exception {
        Long id = insertNotification(owner);
        var route = "/api/notifications/{id}/read";
        mvc.perform(patch(route, id).cookie(new Cookie("access_token", ownerAccess)))
                .andExpect(status().isUnauthorized());
        send(patch(route, id), otherAccess, null).andExpect(status().isForbidden());
        assertThat(database.queryForObject("select read from notification where id = ?", Boolean.class, id))
                .isFalse();
        send(patch(route, id), ownerAccess, null).andExpect(status().isOk());
        entities.flush();
        assertThat(database.queryForObject("select read from notification where id = ?", Boolean.class, id))
                .isTrue();
    }

    @Test
    void exposesProgressFromPostgresOnlyToAnActiveClient() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Suivi personnel", commonId);
        createRecord(habitId, START);
        String progress = "/api/client/progress";
        send(get(progress + "/dashboard").param("asOf", START.toString()), ownerAccess, null)
                .andExpect(status().isOk());
        send(get(progress + "/dashboard").param("period", "invalid"), ownerAccess, null)
                .andExpect(status().isBadRequest());
        send(get(progress + "/history"), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        send(get(progress + "/history"), otherAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        send(get(progress + "/badges"), ownerAccess, null).andExpect(status().isOk());
        send(get(progress + "/dashboard"), adminAccess(), null).andExpect(status().isForbidden());
    }

    @Test
    void filtersProgressHistoryAndPersistsEachEarnedBadgeOnce() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Atteindre un objectif", commonId);
        LocalDate nextDay = START.plusDays(1);
        send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "20", UUID.randomUUID()))
                .andExpect(status().isCreated());
        createRecord(habitId, nextDay);
        String progress = "/api/client/progress";
        send(get(progress + "/history").param("habitId", habitId.toString())
                        .param("from", START.toString()).param("to", START.toString()), ownerAccess, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].habitId").value(habitId.toString()))
                .andExpect(jsonPath("$.items[0].date").value(START.toString()))
                .andExpect(jsonPath("$.days[0].status").value("SUCCESS"));
        send(get(progress + "/badges").param("asOf", nextDay.toString()), ownerAccess, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bestStreak").value(1))
                .andExpect(jsonPath("$.newBadges[0].code").value("FIRST_STEP"))
                .andExpect(jsonPath("$.newBadges[0].awardedOn").value(nextDay.toString()))
                .andExpect(jsonPath("$.badges[1].obtained").value(false));
        send(get(progress + "/badges").param("asOf", nextDay.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.newBadges").isEmpty())
                .andExpect(jsonPath("$.badges[0].obtained").value(true));
        assertThat(database.queryForObject("select count(*) from user_badge where user_id = ?",
                Integer.class, owner.getId())).isEqualTo(1);
    }

    @Test
    void rejectsInvalidProgressPaginationDateRangesAndFutureDates() throws Exception {
        String history = "/api/client/progress/history";
        send(get(history).param("page", "-1"), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(history).param("size", "0"), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(history).param("size", "201"), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(history).param("from", START.plusDays(1).toString()).param("to", START.toString()),
                ownerAccess, null).andExpect(status().isBadRequest());
        send(get("/api/client/progress/badges").param("asOf", LocalDate.now().plusDays(7).toString()),
                ownerAccess, null).andExpect(status().isBadRequest());
    }

    @Test
    void managesRemindersOnlyForTheHabitOwnerAndRejectsDuplicateSchedules() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Rappels personnels", commonId);
        String reminders = HABITS + "/" + habitId + "/reminders";
        var original = Map.of("reminderTime", "06:45:27", "daysOfWeek", List.of("FRIDAY", "MONDAY"),
                "timeZone", "UTC", "enabled", false);
        JsonNode created = read(send(post(reminders), ownerAccess, original)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.daysOfWeek[0]").value("MONDAY"))
                .andExpect(jsonPath("$.reminderTime").value("06:45:00"))
                .andExpect(jsonPath("$.enabled").value(false)).andReturn());
        String reminder = reminders + "/" + created.path("id").asText();
        send(get(reminders), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.path("id").asText()));
        send(get(reminder), otherAccess, null).andExpect(status().isNotFound());
        send(post(reminders), ownerAccess, original).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("REMINDER_CONFLICT"));
        send(post(reminders), ownerAccess, Map.of("reminderTime", "06:45", "daysOfWeek", List.of(),
                "timeZone", "UTC")).andExpect(status().isBadRequest());
        var updated = Map.of("reminderTime", "07:30", "daysOfWeek", List.of("WEDNESDAY"),
                "timeZone", "Europe/Paris", "enabled", false);
        send(put(reminder), ownerAccess, updated).andExpect(status().isOk())
                .andExpect(jsonPath("$.timeZone").value("Europe/Paris"));
        send(patch(reminder + "/enabled"), ownerAccess, Map.of("enabled", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
        send(delete(reminder), ownerAccess, null).andExpect(status().isNoContent());
        send(get(reminder), ownerAccess, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("REMINDER_NOT_FOUND"));
    }

    @Test
    void disabledPushStillCreatesAnInboxItemThatOnlyItsOwnerCanReadAndDelete() throws Exception {
        String inbox = "/api/notifications";
        String prefs = inbox + "/preferences";
        send(put(prefs), ownerAccess, Map.of("notificationsEnabled", false,
                "notificationFrequency", "DAILY_SUMMARY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationsEnabled").value(false));
        send(get(prefs), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationFrequency").value("DAILY_SUMMARY"));
        JsonNode sent = read(send(post(inbox + "/test"), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.pushStatus").value("SKIPPED_BY_PREFERENCE")).andReturn());
        long id = sent.path("notificationId").asLong();
        send(get(inbox + "/paged").param("size", "1"), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id));
        send(get(inbox + "/unread/count"), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        send(get(inbox + "/{id}", id), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(false));
        send(get(inbox + "/{id}", id), otherAccess, null).andExpect(status().isNotFound());
        send(delete(inbox + "/{id}", id), otherAccess, null).andExpect(status().isNotFound());
        send(patch(inbox + "/read-all"), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1));
        send(get(inbox + "/unread/count"), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        send(delete(inbox + "/{id}", id), ownerAccess, null).andExpect(status().isNoContent());
        send(get(inbox + "/{id}", id), ownerAccess, null).andExpect(status().isNotFound());
    }

    @Test
    void restrictsRoleManagementToAdminsAndRejectsUnknownRoles() throws Exception {
        String admin = adminAccess();
        String client = "/api/admin/clients/" + owner.getId();
        var newRoles = Map.of("roles", List.of("CLIENT", "ADMIN"));
        send(get("/api/admin/roles"), ownerAccess, null).andExpect(status().isForbidden());
        send(put(client + "/roles"), ownerAccess, newRoles).andExpect(status().isForbidden());
        send(get("/api/admin/roles"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("ADMIN"))
                .andExpect(jsonPath("$[0].permissions").isNotEmpty());
        send(put(client + "/roles"), admin, Map.of("roles", List.of("UNKNOWN"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_ROLE_ASSIGNMENT"));
        send(put(client + "/roles"), admin, newRoles).andExpect(status().isOk());
        send(get(client), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2));
        send(get("/api/admin/stats"), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationsLast7Days.length()").value(7));
    }

    @Test
    @Transactional
    void persistedIdentityStaysStableAcrossProxiesAndProfileChanges() {
        var notification = entities.find(Notification.class, insertNotification(owner));
        var push = NotificationPushToken.builder().client(owner).expoPushToken("test-push-token").build();
        var role = Role.builder().name("PROXY_TEST").build();
        var token = Token.builder().user(owner).token("test-activation-code").build();
        entities.persist(push);
        entities.persist(role);
        entities.persist(token);
        entities.flush();
        entities.clear();

        Client reference = entities.getReference(Client.class, owner.getId());
        assertIdentity(owner, reference, other, Client.builder().build(), Client.builder().build());
        var accounts = new HashSet<>(List.of(owner));
        reference.setFirstname("Renamed");
        assertThat(accounts).contains(reference);

        assertIdentity(notification, entities.getReference(Notification.class, notification.getId()),
                Notification.builder().id(notification.getId() + 1).build(), new Notification(), new Notification());
        assertIdentity(push, entities.getReference(NotificationPushToken.class, push.getId()),
                NotificationPushToken.builder().id(push.getId() + 1).build(),
                new NotificationPushToken(), new NotificationPushToken());
        assertIdentity(role, entities.getReference(Role.class, role.getId()),
                Role.builder().id(role.getId() + 1).build(), new Role(), new Role());
        assertIdentity(token, entities.getReference(Token.class, token.getId()),
                Token.builder().id(token.getId() + 1).build(), new Token(), new Token());
    }

    private Long insertNotification(Client client) {
        return database.queryForObject("""
                insert into notification (client_id, title, body, read)
                values (?, 'Rappel de test', 'Vérifier la boîte de réception', false) returning id
                """, Long.class, client.getId());
    }

    private void assertIdentity(Object persisted, Object proxy, Object differentId,
                                Object unsaved, Object anotherUnsaved) {
        assertThat(Hibernate.isInitialized(proxy)).isFalse();
        assertThat(persisted.equals(persisted)).isTrue();
        assertThat(persisted.equals(proxy)).isTrue();
        assertThat(proxy.equals(persisted)).isTrue();
        assertThat(proxy.hashCode()).isEqualTo(persisted.hashCode());
        assertThat(persisted.equals(differentId)).isFalse();
        assertThat(persisted.equals(null)).isFalse();
        assertThat(persisted.equals(new Object())).isFalse();
        assertThat(unsaved.equals(anotherUnsaved)).isFalse();
        assertThat(unsaved.equals(unsaved)).isTrue();
    }

    @Test
    void profilesWithNoStoredNotificationPreferenceUseTheExistingDefault() throws Exception {
        database.update("update client set notification_frequency = null where id = ?", owner.getId());
        send(get("/client/profile"), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.notificationFrequency").value("REALTIME"));
    }

    private ResultActions publicPost(String route, Object body) throws Exception {
        return mvc.perform(post(route).contentType(APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions register(String email, String password) throws Exception {
        return publicPost("/auth/register", Map.of("firstname", "Test", "lastname", "Account",
                "email", email, "password", password));
    }

    private ResultActions login(String email, String password) throws Exception {
        return publicPost("/auth/login", Map.of("email", email, "password", password));
    }

    private String latestCode(String email) {
        return database.queryForObject("""
                select t.token from token t join _user u on u.id = t.user_id
                where u.email = ? order by t.id desc limit 1
                """, String.class, email);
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
    void schedulesADailyGoalAndKeepsThePreviousVersionApplicableUntilTheBoundary() throws Exception {
        UUID id = createHabit(ownerAccess, "Lecture quotidienne", commonId);
        LocalDate today = LocalDate.now(ZoneId.of(GOAL_TIME_ZONE));
        LocalDate tomorrow = today.plusDays(1);

        JsonNode previous = jsonBody(get(APPLICABLE_GOAL, id).param("date", today.toString()), ownerAccess);
        send(post(GOALS, id), ownerAccess, goalRequest("32.125"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.target").value(32.125))
                .andExpect(jsonPath("$.validFrom").value(tomorrow.toString()));

        send(get(GOALS, id), ownerAccess, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(previous.path("id").asText()))
                .andExpect(jsonPath("$[0].target").value(20))
                .andExpect(jsonPath("$[0].validUntil").value(tomorrow.toString()))
                .andExpect(jsonPath("$[1].validFrom").value(tomorrow.toString()));
        send(get(APPLICABLE_GOAL, id).param("date", today.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(20));
        send(get(APPLICABLE_GOAL, id).param("date", tomorrow.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(32.125));
        send(get(APPLICABLE_GOAL, id).param("date", START.minusDays(1).toString()), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
        send(get(HABITS + "/{id}", id), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.initialGoal.target").value(20));
    }

    @Test
    void schedulesAWeeklyGoalOnTheNextMondayAndRejectsASecondFutureVersion() throws Exception {
        UUID id = habitService.create(owner.getId(), new HabitCreateRequest(
                "Lecture hebdomadaire", null, commonId, "pages", HabitFrequency.WEEKLY, START, BigDecimal.TEN)).id();
        LocalDate nextMonday = LocalDate.now(ZoneId.of(GOAL_TIME_ZONE)).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        send(post(GOALS, id), ownerAccess, goalRequest("25"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.validFrom").value(nextMonday.toString()));
        send(post(GOALS, id), ownerAccess, goalRequest("30"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("GOAL_ALREADY_SCHEDULED"));
        send(get(GOALS, id), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void protectsGoalReadsAndWritesByOwnerAndRole() throws Exception {
        UUID id = createHabit(ownerAccess, "Lecture privée", commonId);
        send(get(GOALS, id), otherAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("HABIT_NOT_FOUND"));
        send(get(APPLICABLE_GOAL, id).param("date", START.toString()), otherAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("HABIT_NOT_FOUND"));
        send(post(GOALS, id), otherAccess, goalRequest("22"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("HABIT_NOT_FOUND"));
        send(get(GOALS, id), adminAccess(), null).andExpect(status().isForbidden());
        mvc.perform(get(GOALS, id)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidGoalDatesQuantitiesAndPayloads() throws Exception {
        UUID id = createHabit(ownerAccess, "Cible à valider", commonId);
        send(get(APPLICABLE_GOAL, id), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(APPLICABLE_GOAL, id).param("date", "2026-02-30"), ownerAccess, null)
                .andExpect(status().isBadRequest());
        for (String invalid : List.of("0", "-1", "0.1234", "1000000000")) {
            send(post(GOALS, id), ownerAccess, goalRequest(invalid)).andExpect(status().isBadRequest());
        }
        send(post(GOALS, id), ownerAccess, Map.of("target", 25, "timeZone", "Mars/Olympus"))
                .andExpect(status().isBadRequest());
        send(post(GOALS, id), ownerAccess, Map.of("target", 25, "timeZone", GOAL_TIME_ZONE, "validFrom", START))
                .andExpect(status().isBadRequest());
        send(get(GOALS, id), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void rejectsSchedulingOnArchivedHabitsButKeepsEarlierTargetsReadable() throws Exception {
        UUID id = createHabit(ownerAccess, "Ancienne lecture", commonId);
        LocalDate archiveDate = START.plusDays(2);
        database.update("update habit set archived_on = ? where id = ?", archiveDate, id);

        send(post(GOALS, id), ownerAccess, goalRequest("25"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("HABIT_ARCHIVED"));
        send(get(APPLICABLE_GOAL, id).param("date", archiveDate.minusDays(1).toString()), ownerAccess, null)
                .andExpect(status().isOk());
        send(get(APPLICABLE_GOAL, id).param("date", archiveDate.toString()), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
    }

    @Test
    void serializesTwoConcurrentGoalChangesWithoutCreatingOverlappingVersions() throws Exception {
        UUID id = createHabit(ownerAccess, "Cibles concurrentes", commonId);
        var gate = new CountDownLatch(1);
        Callable<Integer> schedule = () -> {
            gate.await();
            return send(post(GOALS, id), ownerAccess, goalRequest("25")).andReturn().getResponse().getStatus();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(schedule);
            var second = pool.submit(schedule);
            gate.countDown();
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        send(get(GOALS, id), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void updatesOnlyTheQuantityOfTheScheduledGoal() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Modifier une cible future", commonId);
        JsonNode scheduled = scheduleGoal(habitId);
        String goalId = scheduled.path("id").asText();
        String boundary = scheduled.path("validFrom").asText();

        send(put(GOAL_VERSION, goalId), ownerAccess, goalRequest("0")).andExpect(status().isBadRequest());
        send(put(GOAL_VERSION, goalId), ownerAccess, Map.of("target", 30, "timeZone", "Mars/Olympus"))
                .andExpect(status().isBadRequest());
        send(put(GOAL_VERSION, goalId), ownerAccess,
                Map.of("target", 30, "timeZone", GOAL_TIME_ZONE, "validFrom", START))
                .andExpect(status().isBadRequest());
        send(put(GOAL_VERSION, goalId), ownerAccess, goalRequest("30.125"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(goalId))
                .andExpect(jsonPath("$.validFrom").value(boundary))
                .andExpect(jsonPath("$.target").value(30.125));

        send(get(GOALS, habitId), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].target").value(20))
                .andExpect(jsonPath("$[0].validUntil").value(boundary));
        send(get(APPLICABLE_GOAL, habitId).param("date", boundary), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(30.125));
    }

    @Test
    void cancelsAScheduledGoalAndRestoresThePrecedingTarget() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Annuler une cible future", commonId);
        JsonNode scheduled = scheduleGoal(habitId);
        String goalId = scheduled.path("id").asText();
        String boundary = scheduled.path("validFrom").asText();

        send(delete(GOAL_VERSION, goalId), ownerAccess, null).andExpect(status().isBadRequest());
        send(delete(GOAL_VERSION, goalId).param("timeZone", "Mars/Olympus"), ownerAccess, null)
                .andExpect(status().isBadRequest());
        send(deleteGoal(goalId), ownerAccess, null).andExpect(status().isNoContent());
        send(deleteGoal(goalId), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
        send(get(GOALS, habitId), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].validUntil").isEmpty());
        send(get(APPLICABLE_GOAL, habitId).param("date", boundary), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(20));
    }

    @Test
    void cancelsTheFirstGoalOfAnUpcomingHabit() throws Exception {
        LocalDate future = LocalDate.now(ZoneId.of(GOAL_TIME_ZONE)).plusDays(3);
        var request = new HabitCreateRequest("Annuler la première cible", null, commonId, "pages",
                HabitFrequency.DAILY, future, BigDecimal.TEN);
        JsonNode created = read(send(post(HABITS), ownerAccess, request).andExpect(status().isCreated()).andReturn());
        String habitId = created.path("id").asText();

        send(deleteGoal(created.path("initialGoal").path("id").asText()), ownerAccess, null)
                .andExpect(status().isNoContent());
        send(get(GOALS, habitId), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        send(get(APPLICABLE_GOAL, habitId).param("date", future.toString()), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
    }

    @ParameterizedTest
    @EnumSource(HabitFrequency.class)
    void closesTheCurrentGoalAtTheNextPeriodAndPreservesHistory(HabitFrequency frequency) throws Exception {
        var habit = habitService.create(owner.getId(), new HabitCreateRequest(
                "Clôturer une cible", null, commonId, "pages", frequency, START, BigDecimal.TEN));
        String goalId = habit.initialGoal().id().toString();
        LocalDate today = LocalDate.now(ZoneId.of(GOAL_TIME_ZONE));
        LocalDate boundary = frequency == HabitFrequency.DAILY ? today.plusDays(1)
                : today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));

        send(put(GOAL_VERSION, goalId), ownerAccess, goalRequest("30"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("GOAL_NOT_FUTURE"));
        send(deleteGoal(goalId), ownerAccess, null).andExpect(status().isNoContent());
        send(deleteGoal(goalId), ownerAccess, null).andExpect(status().isNoContent());
        send(get(GOALS, habit.id()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(goalId))
                .andExpect(jsonPath("$[0].validUntil").value(boundary.toString()));
        send(get(APPLICABLE_GOAL, habit.id()).param("date", boundary.minusDays(1).toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(10));
        send(get(APPLICABLE_GOAL, habit.id()).param("date", boundary.toString()), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
    }

    @Test
    void cancellingAReplacementDoesNotUndoAnExplicitClosure() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Clôture indépendante", commonId);
        String currentId = jsonBody(get(GOALS, habitId), ownerAccess).get(0).path("id").asText();
        JsonNode scheduled = scheduleGoal(habitId);
        String boundary = scheduled.path("validFrom").asText();

        send(deleteGoal(currentId), ownerAccess, null).andExpect(status().isNoContent());
        send(get(APPLICABLE_GOAL, habitId).param("date", boundary), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(25));
        send(deleteGoal(scheduled.path("id").asText()), ownerAccess, null).andExpect(status().isNoContent());
        send(get(GOALS, habitId), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].validUntil").value(boundary));
        send(get(APPLICABLE_GOAL, habitId).param("date", boundary), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
        assertThat(scheduleGoal(habitId).path("validFrom").asText()).isEqualTo(boundary);
    }

    @Test
    void preventsChangesToHistoricalGoals() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Cible historique", commonId);
        String goalId = jsonBody(get(GOALS, habitId), ownerAccess).get(0).path("id").asText();
        LocalDate end = START.plusDays(3);
        database.update("update habit_goal set valid_until = ? where id = ?", end, UUID.fromString(goalId));

        send(put(GOAL_VERSION, goalId), ownerAccess, goalRequest("30"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("GOAL_NOT_FUTURE"));
        send(deleteGoal(goalId), ownerAccess, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("GOAL_HISTORICAL"));
        send(get(APPLICABLE_GOAL, habitId).param("date", START.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.target").value(20))
                .andExpect(jsonPath("$.validUntil").value(end.toString()));
    }

    @Test
    void protectsFutureGoalChangesByOwnerRoleAndHabitStatus() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Cible protégée", commonId);
        String goalId = scheduleGoal(habitId).path("id").asText();

        send(put(GOAL_VERSION, goalId), otherAccess, goalRequest("30"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
        send(deleteGoal(goalId), otherAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("GOAL_NOT_FOUND"));
        send(deleteGoal(goalId), adminAccess(), null).andExpect(status().isForbidden());
        mvc.perform(deleteGoal(goalId)).andExpect(status().isUnauthorized());
        database.update("update habit set archived_on = ? where id = ?", START.plusDays(1), habitId);
        send(put(GOAL_VERSION, goalId), ownerAccess, goalRequest("30"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("HABIT_ARCHIVED"));
        send(deleteGoal(goalId), ownerAccess, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("HABIT_ARCHIVED"));
    }

    @Test
    void deletesAnUntrackedHabitWithLinkedGoalVersions() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Supprimer avec plusieurs cibles", commonId);
        scheduleGoal(habitId);

        send(delete(HABITS + "/{id}", habitId), ownerAccess, null).andExpect(status().isNoContent());
        assertThat(database.queryForObject("select count(*) from habit_goal where habit_id = ?", Integer.class,
                habitId)).isZero();
    }

    @Test
    void storesMultipleRecordsOnTheSameDayAndReplaysOnlyIdenticalContent() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Plusieurs lectures par jour", commonId);
        UUID key = UUID.randomUUID();
        JsonNode first = read(send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "1.500", key))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.habitId").value(habitId.toString()))
                .andExpect(jsonPath("$.clientKey").value(key.toString()))
                .andExpect(jsonPath("$.recordDate").value(START.toString()))
                .andExpect(jsonPath("$.quantity").value(1.5)).andReturn());
        JsonNode replay = read(send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "1.5", key))
                .andExpect(status().isOk()).andReturn());
        assertThat(replay).isEqualTo(first);
        for (var changed : List.of(recordRequest(START, "2", key), recordRequest(START.plusDays(1), "1.5", key))) {
            send(post(RECORDS, habitId), ownerAccess, changed)
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("RECORD_REPLAY_CONFLICT"));
        }
        send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "100.125", UUID.randomUUID()))
                .andExpect(status().isCreated());
        send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "0", UUID.randomUUID()))
                .andExpect(status().isCreated());
        assertThat(database.queryForObject("select sum(quantity) from habit_record where habit_id = ?",
                BigDecimal.class, habitId)).isEqualByComparingTo("101.625");
        send(get(RECORDS, habitId), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        UUID anotherHabit = createHabit(ownerAccess, "Autre habitude avec la même clé", commonId);
        send(post(RECORDS, anotherHabit), ownerAccess, recordRequest(START, "3", key))
                .andExpect(status().isCreated());
    }

    @Test
    void returnsANewestFirstHistoryWithInclusiveFiltersAndStablePagination() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Historique paginé", commonId);
        LocalDate from = START.plusDays(1);
        LocalDate to = START.plusDays(2);
        createRecord(habitId, START);
        createRecord(habitId, from);
        createRecord(habitId, to);
        createRecord(habitId, to);
        createRecord(habitId, to.plusDays(1));

        var whole = jsonBody(get(RECORDS, habitId).param("from", from.toString()).param("to", to.toString()),
                ownerAccess);
        assertThat(whole.path("size").asInt()).isEqualTo(20);
        assertThat(whole.path("totalElements").asInt()).isEqualTo(3);
        var items = whole.path("items");
        assertThat(List.of(items.get(0).path("recordDate").asText(), items.get(1).path("recordDate").asText(),
                items.get(2).path("recordDate").asText())).containsExactly(to.toString(), to.toString(), from.toString());
        assertThat(items.get(0).path("id").asText()).isLessThan(items.get(1).path("id").asText());
        for (int page = 0; page < 3; page++) {
            send(get(RECORDS, habitId).param("from", from.toString()).param("to", to.toString())
                            .param("page", Integer.toString(page)).param("size", "1"), ownerAccess, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(page))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.items[0].id").value(items.get(page).path("id").asText()));
        }
        send(get(RECORDS, habitId).param("to", START.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        send(get(RECORDS, habitId).param("from", to.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        send(get(RECORDS, habitId).param("to", START.minusDays(1).toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void rejectsInvalidRecordContentDatesAndHistoryParameters() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Valider une réalisation", commonId);
        UUID key = UUID.randomUUID();
        LocalDate today = LocalDate.now(ZoneId.of(GOAL_TIME_ZONE));
        for (String quantity : List.of("-1", "0.0001", "1000000000")) {
            send(post(RECORDS, habitId), ownerAccess, recordRequest(START, quantity, key))
                    .andExpect(status().isBadRequest());
        }
        for (LocalDate date : List.of(START.minusDays(1), today.plusDays(1))) {
            send(post(RECORDS, habitId), ownerAccess, recordRequest(date, "1", key))
                    .andExpect(status().isBadRequest());
        }
        send(post(RECORDS, habitId), ownerAccess,
                Map.of("recordDate", START, "quantity", 1, "clientKey", key, "timeZone", "Mars/Olympus"))
                .andExpect(status().isBadRequest());
        send(post(RECORDS, habitId), ownerAccess, Map.of("recordDate", START, "quantity", 1, "timeZone", GOAL_TIME_ZONE))
                .andExpect(status().isBadRequest());
        send(post(RECORDS, habitId), ownerAccess, Map.of("recordDate", START, "quantity", 1,
                        "clientKey", key, "timeZone", GOAL_TIME_ZONE, "ownerId", other.getId()))
                .andExpect(status().isBadRequest());
        send(get(RECORDS, habitId).param("from", START.plusDays(1).toString()).param("to", START.toString()),
                ownerAccess, null).andExpect(status().isBadRequest());
        send(get(RECORDS, habitId).param("from", "2026-02-30"), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(RECORDS, habitId).param("page", "-1"), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(RECORDS, habitId).param("size", "101"), ownerAccess, null).andExpect(status().isBadRequest());
        send(get(RECORDS, habitId), ownerAccess, null).andExpect(jsonPath("$.totalElements").value(0));
        send(post(RECORDS, habitId), ownerAccess, recordRequest(today, "999999999.999", key))
                .andExpect(status().isCreated());
    }

    @Test
    void validatesTodayInTheProvidedTimeZoneAndPreservesTheCivilDateOnReplay() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Saisie près de la ligne de changement de date", commonId);
        UUID key = UUID.randomUUID();
        String ahead = "Pacific/Kiritimati";
        String behind = "Pacific/Pago_Pago";
        LocalDate date = LocalDate.now(ZoneId.of(ahead));
        var aheadRequest = Map.of("recordDate", date, "quantity", 1, "clientKey", key, "timeZone", ahead);
        var behindRequest = Map.of("recordDate", date, "quantity", 1, "clientKey", key, "timeZone", behind);

        send(post(RECORDS, habitId), ownerAccess, behindRequest).andExpect(status().isBadRequest());
        JsonNode created = read(send(post(RECORDS, habitId), ownerAccess, aheadRequest)
                .andExpect(status().isCreated()).andReturn());
        send(post(RECORDS, habitId), ownerAccess, behindRequest)
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(created.path("id").asText()))
                .andExpect(jsonPath("$.recordDate").value(date.toString()));
    }

    @Test
    void keepsPreArchiveDatesAvailableAndRefusesTheArchiveDateEvenWithAnApplicableGoal() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Historique archivé", commonId);
        LocalDate archiveDate = START.plusDays(2);
        UUID previousKey = createRecord(habitId, START);
        database.update("update habit set archived_on = ? where id = ?", archiveDate, habitId);

        send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "1.25", previousKey))
                .andExpect(status().isOk());
        createRecord(habitId, archiveDate.minusDays(1));
        send(post(RECORDS, habitId), ownerAccess, recordRequest(archiveDate, "1", UUID.randomUUID()))
                .andExpect(status().isBadRequest());
        send(get(RECORDS, habitId), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void protectsRecordsByHabitOwnerAndRole() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Réalisations privées", commonId);
        UUID key = createRecord(habitId, START);
        var replay = recordRequest(START, "1.25", key);

        send(post(RECORDS, habitId), otherAccess, replay)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("HABIT_NOT_FOUND"));
        send(get(RECORDS, habitId), otherAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("HABIT_NOT_FOUND"));
        send(get(RECORDS, UUID.randomUUID()), ownerAccess, null).andExpect(status().isNotFound());
        send(post(RECORDS, habitId), adminAccess(), replay).andExpect(status().isForbidden());
        mvc.perform(get(RECORDS, habitId)).andExpect(status().isUnauthorized());
        owner.setStatus(ClientStatus.BLOCKED);
        clients.saveAndFlush(owner);
        send(get(RECORDS, habitId), ownerAccess, null).andExpect(status().isForbidden());
    }

    @Test
    void concurrentRetriesCreateExactlyOneRecord() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Rejeu simultané", commonId);
        var payload = recordRequest(START, "2", UUID.randomUUID());
        var gate = new CountDownLatch(1);
        Callable<MvcResult> submitRecord = () -> {
            gate.await();
            return send(post(RECORDS, habitId), ownerAccess, payload).andReturn();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(submitRecord);
            var second = pool.submit(submitRecord);
            gate.countDown();
            var firstResult = first.get(15, TimeUnit.SECONDS);
            var secondResult = second.get(15, TimeUnit.SECONDS);
            assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(201, 200);
            assertThat(read(firstResult)).isEqualTo(read(secondResult));
        }
        assertThat(database.queryForObject("select count(*) from habit_record where habit_id = ?",
                Integer.class, habitId)).isEqualTo(1);
    }

    @Test
    void postgresEnforcesRecordUniquenessAndCascadesHabitDeletion() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Réalisations liées à supprimer", commonId);
        UUID key = createRecord(habitId, START);
        String insert = "insert into habit_record (habit_id, record_date, quantity, client_key) values (?, ?, ?, ?)";
        assertThatThrownBy(() -> database.update(insert, habitId, START.plusDays(1), 1, key))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> database.update(insert, habitId, START, -1, UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
        scheduleGoal(habitId);

        send(delete(HABITS + "/{id}", habitId), ownerAccess, null).andExpect(status().isNoContent());
        assertThat(database.queryForObject("select count(*) from habit_record where habit_id = ?",
                Integer.class, habitId)).isZero();
    }

    @Test
    void correctsTheSameRecordAndKeepsItsReplayKey() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Corriger une lecture", commonId);
        UUID key = createRecord(habitId, START);
        JsonNode initial = jsonBody(get(RECORDS, habitId), ownerAccess).path("items").get(0);
        String recordId = initial.path("id").asText();
        LocalDate correctedDate = START.plusDays(1);

        JsonNode corrected = read(send(put(RECORD, recordId), ownerAccess, recordCorrection(correctedDate, "2.375"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(recordId))
                .andExpect(jsonPath("$.habitId").value(habitId.toString()))
                .andExpect(jsonPath("$.clientKey").value(key.toString()))
                .andExpect(jsonPath("$.recordDate").value(correctedDate.toString()))
                .andExpect(jsonPath("$.quantity").value(2.375)).andReturn());
        assertThat(read(send(post(RECORDS, habitId), ownerAccess, recordRequest(correctedDate, "2.375", key))
                .andExpect(status().isOk()).andReturn())).isEqualTo(corrected);
        send(post(RECORDS, habitId), ownerAccess, recordRequest(START, "1.25", key))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("RECORD_REPLAY_CONFLICT"));
        send(get(RECORDS, habitId).param("to", START.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        send(get(RECORDS, habitId).param("from", correctedDate.toString()), ownerAccess, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(recordId));
        assertThat(database.queryForObject("select client_key from habit_record where id = ?",
                UUID.class, UUID.fromString(recordId))).isEqualTo(key);
    }

    @Test
    void validatesCorrectionsAndPreservesPastRecordsOnArchivedHabits() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Corriger une lecture archivée", commonId);
        UUID key = createRecord(habitId, START);
        JsonNode initial = jsonBody(get(RECORDS, habitId), ownerAccess).path("items").get(0);
        String recordId = initial.path("id").asText();
        LocalDate today = LocalDate.now(ZoneId.of(GOAL_TIME_ZONE));
        for (LocalDate date : List.of(START.minusDays(1), today.plusDays(1))) {
            send(put(RECORD, recordId), ownerAccess, recordCorrection(date, "1"))
                    .andExpect(status().isBadRequest());
        }
        for (String quantity : List.of("-1", "0.0001", "1000000000")) {
            send(put(RECORD, recordId), ownerAccess, recordCorrection(START, quantity))
                    .andExpect(status().isBadRequest());
        }
        send(put(RECORD, recordId), ownerAccess, Map.of("recordDate", START, "quantity", 1, "timeZone", "Mars/Olympus"))
                .andExpect(status().isBadRequest());
        send(put(RECORD, recordId), ownerAccess, recordRequest(START, "3", UUID.randomUUID()))
                .andExpect(status().isBadRequest());

        LocalDate archiveDate = START.plusDays(2);
        database.update("update habit set archived_on = ? where id = ?", archiveDate, habitId);
        send(put(RECORD, recordId), ownerAccess, recordCorrection(archiveDate, "1"))
                .andExpect(status().isBadRequest());
        assertThat(jsonBody(get(RECORDS, habitId), ownerAccess).path("items").get(0)).isEqualTo(initial);
        send(put(RECORD, recordId), ownerAccess, recordCorrection(archiveDate.minusDays(1), "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recordDate").value(archiveDate.minusDays(1).toString()))
                .andExpect(jsonPath("$.quantity").value(0))
                .andExpect(jsonPath("$.clientKey").value(key.toString()));
    }

    @Test
    void deletesOnlyTheSelectedRecordAndRemovesItFromHistory() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Retirer une lecture", commonId);
        createRecord(habitId, START);
        createRecord(habitId, START.plusDays(1));
        JsonNode history = jsonBody(get(RECORDS, habitId), ownerAccess).path("items");
        String removedId = history.get(1).path("id").asText();
        database.update("update habit set archived_on = ? where id = ?", START.plusDays(2), habitId);

        send(delete(RECORD, removedId), ownerAccess, null).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        send(delete(RECORD, removedId), ownerAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("RECORD_NOT_FOUND"));
        send(put(RECORD, removedId), ownerAccess, recordCorrection(START, "1"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("RECORD_NOT_FOUND"));
        send(get(RECORDS, habitId), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(history.get(0).path("id").asText()));
        assertThat(database.queryForObject("select count(*) from habit_record where id = ?",
                Integer.class, UUID.fromString(removedId))).isZero();
    }

    @Test
    void protectsDirectRecordMutationsByHabitOwnerRoleAndAccountStatus() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Protéger une réalisation", commonId);
        createRecord(habitId, START);
        JsonNode initial = jsonBody(get(RECORDS, habitId), ownerAccess).path("items").get(0);
        String recordId = initial.path("id").asText();
        var correction = recordCorrection(START, "3");

        send(put(RECORD, recordId), otherAccess, correction)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("RECORD_NOT_FOUND"));
        send(delete(RECORD, recordId), otherAccess, null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("RECORD_NOT_FOUND"));
        send(put(RECORD, recordId), adminAccess(), correction).andExpect(status().isForbidden());
        send(delete(RECORD, recordId), adminAccess(), null).andExpect(status().isForbidden());
        mvc.perform(delete(RECORD, recordId)).andExpect(status().isUnauthorized());
        assertThat(jsonBody(get(RECORDS, habitId), ownerAccess).path("items").get(0)).isEqualTo(initial);

        owner.setStatus(ClientStatus.BLOCKED);
        clients.saveAndFlush(owner);
        send(put(RECORD, recordId), ownerAccess, correction).andExpect(status().isForbidden());
        send(delete(RECORD, recordId), ownerAccess, null).andExpect(status().isForbidden());
    }

    @Test
    void serializesConcurrentCorrectionAndDeletionWithoutRestoringTheRecord() throws Exception {
        UUID habitId = createHabit(ownerAccess, "Modifier et retirer simultanément", commonId);
        createRecord(habitId, START);
        String recordId = jsonBody(get(RECORDS, habitId), ownerAccess).path("items").get(0).path("id").asText();
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var correction = pool.submit(() -> {
                gate.await();
                return send(put(RECORD, recordId), ownerAccess, recordCorrection(START, "3"))
                        .andReturn().getResponse().getStatus();
            });
            var deletion = pool.submit(() -> {
                gate.await();
                return send(delete(RECORD, recordId), ownerAccess, null).andReturn().getResponse().getStatus();
            });
            gate.countDown();
            assertThat(correction.get(15, TimeUnit.SECONDS)).isIn(200, 404);
            assertThat(deletion.get(15, TimeUnit.SECONDS)).isEqualTo(204);
        }
        send(get(RECORDS, habitId), ownerAccess, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    private Map<String, Object> recordCorrection(LocalDate date, String quantity) {
        return Map.of("recordDate", date, "quantity", new BigDecimal(quantity), "timeZone", GOAL_TIME_ZONE);
    }

    private Map<String, Object> recordRequest(LocalDate date, String quantity, UUID clientKey) {
        return Map.of("recordDate", date, "quantity", new BigDecimal(quantity),
                "clientKey", clientKey, "timeZone", GOAL_TIME_ZONE);
    }

    private UUID createRecord(UUID habitId, LocalDate date) throws Exception {
        UUID key = UUID.randomUUID();
        send(post(RECORDS, habitId), ownerAccess, recordRequest(date, "1.25", key))
                .andExpect(status().isCreated());
        return key;
    }

    private JsonNode scheduleGoal(UUID habitId) throws Exception {
        return read(send(post(GOALS, habitId), ownerAccess, goalRequest("25"))
                .andExpect(status().isCreated()).andReturn());
    }

    private MockHttpServletRequestBuilder deleteGoal(String goalId) {
        return delete(GOAL_VERSION, goalId).param("timeZone", GOAL_TIME_ZONE);
    }

    private Map<String, Object> goalRequest(String target) {
        return Map.of("target", new BigDecimal(target), "timeZone", GOAL_TIME_ZONE);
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

        assertThat(Flyway.configure().dataSource(upgrade).target("4").load().migrate().migrationsExecuted)
                .isEqualTo(1);

        assertThat(upgradedDatabase.queryForList("select id, name, icon from category order by id"))
                .containsExactlyElementsOf(before);
        assertThat(upgradedDatabase.queryForObject("select count(*) from category where owner_id is null",
                Integer.class)).isEqualTo(4);
        assertThat(upgradedDatabase.queryForObject("select count(*) from habit_goal", Integer.class)).isZero();

        upgradedDatabase.update("""
                insert into _user (id, account_locked, enabled, failed_attempts, lock_level)
                values (1, false, true, 0, 0)
                """);
        upgradedDatabase.update("""
                insert into client (id, notifications_enabled, onboarding_completed) values (1, false, false)
                """);
        UUID habitId = upgradedDatabase.queryForObject("""
                insert into habit (owner_id, category_id, title, unit, frequency, start_date)
                values (1, (select min(id) from category), 'Lecture V4', 'pages', 'DAILY', '2026-11-20')
                returning id
                """, UUID.class);
        UUID previous = upgradedDatabase.queryForObject("""
                insert into habit_goal (habit_id, target, valid_from, valid_until)
                values (?, 20, '2026-11-20', '2026-12-31') returning id
                """, UUID.class, habitId);
        UUID replacement = upgradedDatabase.queryForObject("""
                insert into habit_goal (habit_id, target, valid_from)
                values (?, 30, '2026-12-31') returning id
                """, UUID.class, habitId);

        assertThat(Flyway.configure().dataSource(upgrade).target("5").load().migrate().migrationsExecuted)
                .isEqualTo(1);
        assertThat(upgradedDatabase.queryForObject("select replaced_goal_id from habit_goal where id = ?",
                UUID.class, replacement)).isEqualTo(previous);
        assertThat(upgradedDatabase.queryForObject("select replaced_goal_valid_until from habit_goal where id = ?",
                LocalDate.class, replacement)).isNull();
        assertThat(database.queryForObject("select version from flyway_schema_history where version = '5' and success",
                String.class)).isEqualTo("5");
        assertThat(Flyway.configure().dataSource(upgrade).target("6").load().migrate().migrationsExecuted)
                .isEqualTo(1);
        assertThat(Flyway.configure().dataSource(upgrade).load().migrate().migrationsExecuted).isEqualTo(6);
        assertThat(upgradedDatabase.update("""
                insert into habit_record (habit_id, record_date, quantity, client_key)
                values (?, '2026-11-20', 1.25, ?)
                """, habitId, UUID.randomUUID())).isEqualTo(1);
        assertThat(database.queryForObject("select version from flyway_schema_history where version = '6' and success",
                String.class)).isEqualTo("6");
    }

    @Test
    void documentsBothPrivateResourcesWithoutPublishingThePrincipal() throws Exception {
        mvc.perform(get("/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/client/habits'].get.parameters.length()").value(6))
                .andExpect(jsonPath("$.paths['/api/client/habits'].post.responses['201'].content").exists())
                .andExpect(jsonPath("$.paths['/api/client/habits/{habitId}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/client/goals/{goalId}'].put.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/client/goals/{goalId}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/client/habits/{habitId}/records'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/client/habits/{habitId}/records'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/client/records/{recordId}'].put.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/client/records/{recordId}'].delete.responses['204']").exists())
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
