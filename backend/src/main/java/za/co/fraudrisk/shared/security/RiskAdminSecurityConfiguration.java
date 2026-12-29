package za.co.fraudrisk.shared.security;

import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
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
@Profile("!production")
public class RiskAdminSecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/**",
                                "/error")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/csrf")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("RISK_ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/customers",
                                "/api/v1/transactions")
                        .permitAll()
                        .requestMatchers(
                                "/api/v1/customers",
                                "/api/v1/customers/**",
                                "/api/v1/transactions",
                                "/api/v1/transactions/**")
                        .hasRole("RISK_ADMIN")
                        // Unknown routes are denied until explicitly classified.
                        .anyRequest()
                        .denyAll()
                )
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .ignoringRequestMatchers(RiskAdminSecurityConfiguration::isPublicIntakePost)
                );

        return http.build();
    }

    private static boolean isPublicIntakePost(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return false;
        }

        return request.getRequestURI().endsWith("/api/v1/customers")
                || request.getServletPath().endsWith("/api/v1/customers")
                || request.getRequestURI().endsWith("/api/v1/transactions")
                || request.getServletPath().endsWith("/api/v1/transactions");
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
                            + "must be configured.");
        }

        if (!usernameConfigured) {
            return new InMemoryUserDetailsManager();
        }

        if (password.length() < 24
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(
                    "Risk administrator password must contain at least 24 characters "
                            + "and no more than 72 UTF-8 bytes.");
        }

        UserDetails administrator = User.builder()
                .username(username.trim())
                .password(passwordEncoder.encode(password))
                .roles("RISK_ADMIN")
                .build();

        return new InMemoryUserDetailsManager(administrator);
    }
}
