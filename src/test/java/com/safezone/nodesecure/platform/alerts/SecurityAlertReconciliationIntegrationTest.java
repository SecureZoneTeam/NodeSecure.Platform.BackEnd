package com.safezone.nodesecure.platform.alerts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safezone.nodesecure.platform.support.MySqlTestContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Reconciliation of security alerts from the web app (POST /api/v1/security-alerts/{id}/reconciliation)
 * against a real MySQL 8 container. Reproduces the 404 reported in production: an alert of the owner's
 * warehouse linked to a physical event of another organization could never be reconciled.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "iam.seed-demo-data=false"
})
@AutoConfigureMockMvc
class SecurityAlertReconciliationIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        var mysql = MySqlTestContainer.get();
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;
    private String suffix;

    private record Session(String token, long organizationId, String username) {
    }

    /** Owner A and owner B (each with one warehouse and a zone), an operator of B and one physical event per organization. */
    private record World(Session ownerA, Session ownerB, Session operatorB, long warehouseA, long warehouseB,
                         long eventA, long eventB) {
    }

    @BeforeEach
    void isolationGuard() throws Exception {
        try (var connection = dataSource.getConnection()) {
            MySqlTestContainer.assertIsolated(connection.getMetaData().getURL());
        }
        jdbc = new JdbcTemplate(dataSource);
        suffix = UUID.randomUUID().toString().substring(0, 6);
    }

    @Test
    void ownerReconcilesAnAlertLinkedToAPhysicalEventOfAnotherOrganization() throws Exception {
        World world = world();
        // Alert created before the link was validated (the case of alert 5 in production).
        long alertId = insertOpenAlert(world.warehouseB(), world.eventA());

        JsonNode reconciled = body(call(post(reconciliation(alertId)).content("{}"), world.ownerB(), 200));

        assertThat(reconciled.get("status").asText()).isEqualTo("RECONCILED");
        assertThat(reconciled.get("resolvedBy").asText()).isEqualTo(world.ownerB().username());
        Map<String, Object> row = alertRow(alertId);
        assertThat(row.get("status")).isEqualTo("RECONCILED");
        assertThat(row.get("resolved_at")).isNotNull();
        assertThat(row.get("justification")).isNull();
        // The event of organization A is never modified by organization B.
        assertThat(isReconciled(world.eventA())).isFalse();
    }

    @Test
    void ownerReconcilesItsAlertWithAJustificationAndTheEventIsMarkedAsReconciled() throws Exception {
        World world = world();
        long alertId = raise(world.ownerB(), world.warehouseB(), world.eventB(), 201).get("id").asLong();

        JsonNode reconciled = body(call(post(reconciliation(alertId))
                .content("{\"justification\":\"Conteo físico sin diferencias\"}"), world.ownerB(), 200));

        assertThat(reconciled.get("status").asText()).isEqualTo("RECONCILED");
        assertThat(reconciled.get("justification").asText()).isEqualTo("Conteo físico sin diferencias");
        assertThat(alertRow(alertId).get("justification")).isEqualTo("Conteo físico sin diferencias");
        assertThat(isReconciled(world.eventB())).isTrue();
        // The list read by the web app right after the action already shows the new status.
        JsonNode fromApi = body(call(get("/api/v1/security-alerts/" + alertId), world.ownerB(), 200));
        assertThat(fromApi.get("status").asText()).isEqualTo("RECONCILED");
        // A closed alert cannot be closed again.
        call(post(reconciliation(alertId)).content("{}"), world.ownerB(), 409);
    }

    @Test
    void alertsCannotBeLinkedToAPhysicalEventOfAnotherOrganizationOrWarehouse() throws Exception {
        World world = world();

        raise(world.ownerB(), world.warehouseB(), world.eventA(), 404);   // event of organization A
        raise(world.ownerB(), world.warehouseB(), 987654321L, 404);       // event that does not exist
        raise(world.ownerA(), world.warehouseA(), world.eventA(), 201);   // own event and warehouse: allowed
    }

    @Test
    void reconciliationKeepsItsSecurityRules() throws Exception {
        World world = world();
        long alertId = raise(world.ownerB(), world.warehouseB(), world.eventB(), 201).get("id").asLong();

        call(post(reconciliation(alertId)).content("{}"), world.operatorB(), 403);   // no alerts.manage
        call(post(reconciliation(alertId)).content("{}"), world.ownerA(), 404);      // alert of another organization
        call(post(reconciliation(987654321L)).content("{}"), world.ownerB(), 404);   // alert that does not exist
        call(post(reconciliation(alertId)).content("{\"justification\":\"" + "x".repeat(301) + "\"}"),
                world.ownerB(), 400);                                                  // justification too long

        assertThat(alertRow(alertId).get("status")).isEqualTo("OPEN");
        assertThat(isReconciled(world.eventB())).isFalse();
    }

    // ---------------------------------------------------------------- fixtures

    private World world() throws Exception {
        Session ownerA = signUp("ownera" + suffix, "Organización A " + suffix);
        Session ownerB = signUp("ownerb" + suffix, "Organización B " + suffix);
        call(post("/api/v1/subscriptions").content("{\"planCode\":\"PREMIUM\"}"), ownerA, 201);
        call(post("/api/v1/subscriptions").content("{\"planCode\":\"PREMIUM\"}"), ownerB, 201);
        long warehouseA = createWarehouse(ownerA, "Almacén A");
        long warehouseB = createWarehouse(ownerB, "Almacén B");
        long zoneA = createZone(ownerA, warehouseA);
        long zoneB = createZone(ownerB, warehouseB);
        call(post("/api/v1/users").content(json.writeValueAsString(Map.of(
                "fullName", "Operador B", "email", "opb" + suffix + "@nodesecure.test", "username", "opb" + suffix,
                "password", "Secret-123", "role", "ROLE_OPERATOR", "warehouseIds", java.util.List.of(warehouseB)))),
                ownerB, 201);
        Session operatorB = signIn("opb" + suffix);
        long eventA = insertPhysicalEvent(ownerA.organizationId(), zoneA);
        long eventB = insertPhysicalEvent(ownerB.organizationId(), zoneB);
        return new World(ownerA, ownerB, operatorB, warehouseA, warehouseB, eventA, eventB);
    }

    private JsonNode raise(Session session, long warehouseId, long physicalEventId, int expectedStatus) throws Exception {
        MvcResult result = call(post("/api/v1/security-alerts").content("{\"warehouseId\":" + warehouseId
                + ",\"physicalEventId\":" + physicalEventId
                + ",\"alertType\":\"UNAUTHORIZED_ACCESS\",\"message\":\"Apertura fuera de turno\"}"), session, expectedStatus);
        return body(result);
    }

    private static String reconciliation(long alertId) {
        return "/api/v1/security-alerts/" + alertId + "/reconciliation";
    }

    private long insertPhysicalEvent(long companyId, long zoneId) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("INSERT INTO physical_events "
                    + "(company_id, sensor_node_id, zone_id, event_type, occurred_at, reconciled) VALUES (?, 1, ?, 'DOOR_OPENED', ?, b'0')",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, companyId);
            ps.setLong(2, zoneId);
            ps.setTimestamp(3, Timestamp.from(Instant.parse("2026-11-29T23:30:00Z")));
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private long insertOpenAlert(long warehouseId, long physicalEventId) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("INSERT INTO security_alerts "
                    + "(warehouse_id, zone_id, physical_event_id, alert_type, severity, status, message, raised_at) "
                    + "VALUES (?, NULL, ?, 'UNAUTHORIZED_ACCESS', 'CRITICAL', 'OPEN', 'Alerta heredada', ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, warehouseId);
            ps.setLong(2, physicalEventId);
            ps.setTimestamp(3, Timestamp.from(Instant.parse("2026-11-29T23:30:05Z")));
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private Map<String, Object> alertRow(long alertId) {
        return jdbc.queryForMap("SELECT status, justification, resolved_at, resolved_by FROM security_alerts WHERE id = ?", alertId);
    }

    private boolean isReconciled(long eventId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT reconciled FROM physical_events WHERE id = ?", Boolean.class, eventId));
    }

    private Session signUp(String username, String organization) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/authentication/sign-up").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("fullName", "Owner " + username,
                        "email", username + "@nodesecure.test", "username", username, "password", "Secret-123",
                        "organizationName", organization)))).andReturn();
        assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString()).isEqualTo(201);
        JsonNode node = body(result);
        return new Session(node.get("token").asText(), node.get("organizationId").asLong(), username);
    }

    private Session signIn(String username) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/authentication/sign-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"Secret-123\"}")).andReturn();
        assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString()).isEqualTo(200);
        JsonNode node = body(result);
        return new Session(node.get("token").asText(), node.get("organizationId").asLong(), username);
    }

    private long createWarehouse(Session owner, String name) throws Exception {
        return body(call(post("/api/v1/warehouses").content("{\"name\":\"" + name + " " + suffix
                + "\",\"street\":\"Av. Test 123\",\"district\":\"Ate\",\"city\":\"Lima\",\"country\":\"PE\"}"), owner, 201))
                .get("id").asLong();
    }

    private long createZone(Session owner, long warehouseId) throws Exception {
        return body(call(post("/api/v1/warehouse-zones").content("{\"warehouseId\":" + warehouseId
                + ",\"name\":\"Bóveda\",\"code\":\"ZN-BOV\",\"riskLevel\":\"CRITICAL\","
                + "\"openingShiftStart\":\"08:00\",\"openingShiftEnd\":\"18:00\"}"), owner, 201)).get("id").asLong();
    }

    private MvcResult call(MockHttpServletRequestBuilder request, Session session, int expectedStatus) throws Exception {
        MvcResult result = mvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + session.token())).andReturn();
        assertThat(result.getResponse().getStatus())
                .as("%s %s -> %s", result.getRequest().getMethod(), result.getRequest().getRequestURI(),
                        result.getResponse().getContentAsString())
                .isEqualTo(expectedStatus);
        return result;
    }

    private JsonNode body(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        return content.isBlank() ? json.createObjectNode() : json.readTree(content);
    }
}
