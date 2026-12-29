package za.co.fraudrisk.shared.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductionOidcEndpointPolicyTest {

    @Test
    void acceptsHttpsIssuerAndJwksEndpoints() {
        assertEquals(
                "https://identity.example.test/.well-known/jwks.json",
                ProductionSecurityConfiguration.requireHttpsEndpoint(
                        "https://identity.example.test/.well-known/jwks.json",
                        "OIDC_JWK_SET_URI"));
    }

    @Test
    void rejectsPlainHttpIdentityEndpoints() {
        assertThrows(IllegalStateException.class,
                () -> ProductionSecurityConfiguration.requireHttpsEndpoint(
                        "http://identity.example.test/jwks",
                        "OIDC_JWK_SET_URI"));
    }

    @Test
    void rejectsMissingIdentityAudience() {
        assertThrows(IllegalStateException.class,
                () -> ProductionSecurityConfiguration.requireAudience(" "));
    }

    @Test
    void normalizesConfiguredAudienceWhitespace() {
        assertEquals("fraud-risk-engine",
                ProductionSecurityConfiguration.requireAudience(" fraud-risk-engine "));
    }
}
