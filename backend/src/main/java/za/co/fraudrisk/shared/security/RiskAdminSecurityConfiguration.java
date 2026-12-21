package za.co.fraudrisk.shared.security;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

@Configuration
@EnableWebSecurity
public class RiskAdminSecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("RISK_ADMIN")
                        // Customer and transaction creation are public intake APIs.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/customers",
                                "/api/v1/transactions")
                        .permitAll()
                        // Customer management, transaction lookup and manual
                        // evaluation are restricted to risk administrators.
                        .requestMatchers(
                                "/api/v1/customers",
                                "/api/v1/customers/**",
                                "/api/v1/transactions/**")
                        .hasRole("RISK_ADMIN")
                        .anyRequest()
                        .permitAll()
                )
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        // Only public intake POSTs bypass CSRF. Administrative
                        // customer and transaction actions remain CSRF protected.
                        .ignoringRequestMatchers(request ->
                                HttpMethod.POST.matches(request.getMethod())
                                        && (request.getRequestURI().endsWith("/api/v1/customers")
                                            || request.getServletPath().endsWith(
                                                "/api/v1/customers")
                                            || request.getRequestURI().endsWith(
                                                "/api/v1/transactions")
                                            || request.getServletPath().endsWith(
                                                "/api/v1/transactions"))
                        )
                );

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public UserDetailsService riskAdminUserDetailsService(
            @Value("${fraud-risk.admin.username:}") String username,
            @Value("${fraud-risk.admin.password:}") String password,
            PasswordEncoder passwordEncoder) {

        boolean usernameConfigured = StringUtils.hasText(username);
        boolean passwordConfigured = StringUtils.hasText(password);

        if (usernameConfigured != passwordConfigured) {
            throw new IllegalStateException(
                    "Both risk administrator username and password "
                            + "must be configured."
            );
        }

        // Fail closed: no administrator account exists until credentials
        // are supplied through the environment.
        if (!usernameConfigured) {
            return new InMemoryUserDetailsManager();
        }

        if (password.length() < 24
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(
                    "Risk administrator password must contain "
                            + "at least 24 characters and no more than "
                            + "72 UTF-8 bytes."
            );
        }

        UserDetails administrator = User.builder()
                .username(username.trim())
                .password(passwordEncoder.encode(password))
                .roles("RISK_ADMIN")
                .build();

        return new InMemoryUserDetailsManager(administrator);
    }
}
