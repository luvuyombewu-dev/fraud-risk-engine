package za.co.fraudrisk;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "security.oidc.issuer-uri=https://identity.example.test/",
        "security.oidc.jwk-set-uri=https://identity.example.test/.well-known/jwks.json",
        "security.oidc.audience=fraud-risk-engine"
})
@AutoConfigureMockMvc
@ActiveProfiles("production")
class ProductionSecurityConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtAuthenticationConverter riskJwtAuthenticationConverter;

    @Test
    void rejectsUnauthenticatedAdministrativeRequests() throws Exception {
        mockMvc.perform(get("/api/v1/admin/security-probe"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsBasicAuthenticationInProductionProfile() throws Exception {
        mockMvc.perform(get("/api/v1/admin/security-probe")
                        .with(httpBasic("ci-risk-admin",
                                "ci-only-admin-password-for-automated-tests-0123456789")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsAuthenticatedTokensWithoutRiskAdminRole() throws Exception {
        mockMvc.perform(get("/api/v1/admin/security-probe")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("SCOPE_openid"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptsRiskAdminBearerPrincipalForAdministrativeRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/admin/security-probe")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("ROLE_RISK_ADMIN"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void deniesUnclassifiedRoutesEvenToAuthenticatedAdministrators() throws Exception {
        mockMvc.perform(get("/api/v1/unclassified-route")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("ROLE_RISK_ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicCustomerIntakeDoesNotRequireBasicCredentialsOrCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicTransactionIntakeDoesNotRequireBasicCredentialsOrCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", "production-intake-security-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void healthLivenessProbeRemainsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());
    }

    @Test
    void mapsOnlyExplicitRiskAdminJwtRoleClaimToAdminAuthority() {
        Jwt token = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("sub", "risk-analyst")
                .claim("roles", List.of("RISK_ADMIN"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();

        var authentication = riskJwtAuthenticationConverter.convert(token);

        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_RISK_ADMIN")));
    }
}
