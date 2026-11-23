
package za.co.fraudrisk;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RiskAdminSecurityConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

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
}
