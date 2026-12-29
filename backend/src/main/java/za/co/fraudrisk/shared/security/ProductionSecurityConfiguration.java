package za.co.fraudrisk.shared.security;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@Profile("production")
public class ProductionSecurityConfiguration {

    @Bean
    SecurityFilterChain productionSecurityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter riskJwtAuthenticationConverter)
            throws Exception {

        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/**",
                                "/error")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/customers",
                                "/api/v1/transactions")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("RISK_ADMIN")
                        .requestMatchers(
                                "/api/v1/customers",
                                "/api/v1/customers/**",
                                "/api/v1/transactions",
                                "/api/v1/transactions/**")
                        .hasRole("RISK_ADMIN")
                        .anyRequest()
                        .denyAll()
                )
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(
                                riskJwtAuthenticationConverter)))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                // Bearer tokens are explicitly supplied in Authorization headers, not ambient cookies.
                .csrf(AbstractHttpConfigurer::disable)
                .headers(Customizer.withDefaults());

        return http.build();
    }

    @Bean
    JwtDecoder productionJwtDecoder(
            @Value("${security.oidc.jwk-set-uri}") String jwkSetUri,
            @Value("${security.oidc.issuer-uri}") String issuerUri,
            @Value("${security.oidc.audience}") String audience) {

        String trustedJwkSetUri = requireHttpsEndpoint(jwkSetUri, "OIDC_JWK_SET_URI");
        String trustedIssuerUri = requireHttpsEndpoint(issuerUri, "OIDC_ISSUER_URI");
        String requiredAudience = requireAudience(audience);

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(trustedJwkSetUri).build();
        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(trustedIssuerUri);
        OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                jwt.getAudience().contains(requiredAudience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                                "invalid_token",
                                "The access token does not contain the required audience.",
                                null));

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                issuerValidator, audienceValidator));
        return decoder;
    }

    static String requireHttpsEndpoint(String value, String settingName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(settingName + " must be configured.");
        }

        URI endpoint;
        try {
            endpoint = URI.create(value.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    settingName + " must be a valid HTTPS URL.", exception);
        }

        if (!"https".equalsIgnoreCase(endpoint.getScheme())
                || endpoint.getHost() == null
                || endpoint.getUserInfo() != null) {
            throw new IllegalStateException(
                    settingName + " must be an HTTPS URL without embedded credentials.");
        }

        return endpoint.toString();
    }

    static String requireAudience(String audience) {
        if (audience == null || audience.isBlank()) {
            throw new IllegalStateException("OIDC_AUDIENCE must be configured.");
        }
        return audience.trim();
    }

    @Bean
    JwtAuthenticationConverter riskJwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopeAuthorities =
                new JwtGrantedAuthoritiesConverter();

        Converter<Jwt, Collection<GrantedAuthority>> authoritiesConverter = jwt -> {
            Collection<GrantedAuthority> authorities = new ArrayList<>();
            Collection<GrantedAuthority> scopes = scopeAuthorities.convert(jwt);
            if (scopes != null) {
                authorities.addAll(scopes);
            }

            List<String> roles = jwt.getClaimAsStringList("roles");
            if (roles != null) {
                roles.stream()
                        .filter(role -> role != null && !role.isBlank())
                        .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                        .map(SimpleGrantedAuthority::new)
                        .forEach(authorities::add);
            }

            return authorities;
        };

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }
}
