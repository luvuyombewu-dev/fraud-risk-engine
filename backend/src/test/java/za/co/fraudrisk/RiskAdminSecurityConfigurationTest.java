package za.co.fraudrisk;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RiskAdminSecurityConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;


    @Test
    void deniesUnclassifiedRoutesByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/unclassified-route")
                        .with(user("ordinary-user").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void exposesLivenessProbeWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void rejectsUnauthenticatedAdminRequest() throws Exception {

        mockMvc.perform(
                        get("/api/v1/admin/security-probe")
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsUserWithoutRiskAdminRole() throws Exception {

        mockMvc.perform(
                        get("/api/v1/admin/security-probe")
                                .with(user("ordinary-user").roles("USER"))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsUserWithRiskAdminRoleThroughSecurityFilter() throws Exception {

        mockMvc.perform(
                        get("/api/v1/admin/security-probe")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void adminPostRequiresCsrfToken() throws Exception {

        mockMvc.perform(
                        post("/api/v1/admin/security-probe")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPostAcceptsCsrfToken() throws Exception {

        mockMvc.perform(
                        post("/api/v1/admin/security-probe")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void customerListingRequiresRiskAdministrator() throws Exception {
        mockMvc.perform(get("/api/v1/customers"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerLifecycleMutationRequiresRiskAdministrator() throws Exception {
        mockMvc.perform(patch("/api/v1/customers/{customerId}/suspend", UUID.randomUUID())
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void transactionLookupRequiresRiskAdministrator() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/{transactionId}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void manualTransactionEvaluationRequiresRiskAdministrator() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/transactions/{transactionId}/evaluate",
                        UUID.randomUUID())
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void publicTransactionIntakeDoesNotRequireAdministratorOrCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "security-intake-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicCustomerIntakeDoesNotRequireAdministratorOrCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void exposesCsrfTokenForSessionBasedApiClients() throws Exception {

        MvcResult tokenResult = mockMvc.perform(get("/api/v1/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
                .andReturn();

        MockHttpSession session = (MockHttpSession)
                tokenResult.getRequest().getSession(false);
        assertNotNull(session);

        JsonNode tokenResponse = objectMapper.readTree(
                tokenResult.getResponse().getContentAsString()
        );
        String csrfToken = tokenResponse.get("token").stringValue();
        assertFalse(csrfToken.isBlank());

        mockMvc.perform(
                        post("/api/v1/admin/security-probe")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .session(session)
                                .header("X-CSRF-TOKEN", csrfToken)
                )
                .andExpect(status().isNotFound());
    }
}
