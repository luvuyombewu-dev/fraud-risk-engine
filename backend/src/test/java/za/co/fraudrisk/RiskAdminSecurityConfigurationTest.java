package za.co.fraudrisk;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
    void exposesCookieAndHeaderCsrfTokenForApiClients() throws Exception {

        MvcResult tokenResult = mockMvc.perform(get("/api/v1/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andReturn();

        Cookie csrfCookie = tokenResult.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(csrfCookie);

        JsonNode tokenResponse = objectMapper.readTree(
                tokenResult.getResponse().getContentAsString()
        );
        String csrfToken = tokenResponse.get("token").stringValue();

        assertFalse(csrfToken.isBlank());

        mockMvc.perform(
                        post("/api/v1/admin/security-probe")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .cookie(csrfCookie)
                                .header("X-XSRF-TOKEN", csrfToken)
                )
                .andExpect(status().isNotFound());
    }
}
