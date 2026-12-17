package za.co.fraudrisk;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RiskAdminSecurityIntegrationTest {

    private static final String AJAX_HEADER = "X-Requested-With";
    private static final String AJAX_VALUE = "XMLHttpRequest";
    private static final String ADMIN_RULE_SETS = "/api/v1/admin/risk-rule-sets";

    @Autowired
    private MockMvc mockMvc;

    @Value("${fraud-risk.admin.username}")
    private String adminUsername;

    @Value("${fraud-risk.admin.password}")
    private String adminPassword;

    @Test
    void configuredAdministratorCanObtainCsrfToken() throws Exception {
        mockMvc.perform(get("/api/v1/csrf")
                        .with(httpBasic(adminUsername, adminPassword))
                        .header(AJAX_HEADER, AJAX_VALUE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"));
    }

    @Test
    void configuredAdministratorCanReadAdministrativeEndpoints() throws Exception {
        mockMvc.perform(get(ADMIN_RULE_SETS + "?page=0&size=1")
                        .with(httpBasic(adminUsername, adminPassword))
                        .header(AJAX_HEADER, AJAX_VALUE))
                .andExpect(status().isOk());
    }

    @Test
    void authenticatedUserWithoutRiskAdminRoleIsForbidden() throws Exception {
        mockMvc.perform(get(ADMIN_RULE_SETS)
                        .with(user("ordinary-user"))
                        .header(AJAX_HEADER, AJAX_VALUE))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidAjaxBasicCredentialsReturnUnauthorizedWithoutBrowserChallenge()
            throws Exception {
        mockMvc.perform(get("/api/v1/csrf")
                        .with(httpBasic("invalid-user", "invalid-password"))
                        .header(AJAX_HEADER, AJAX_VALUE))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"));
    }
}
