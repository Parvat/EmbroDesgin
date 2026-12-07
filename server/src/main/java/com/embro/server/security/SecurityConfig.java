package com.embro.server.security;

import com.embro.server.AppProperties;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * One account, password stored as a bcrypt hash, session cookie (spec: Login and hosting).
 * <ul>
 *   <li>{@code POST /api/login} with {@code username} and {@code password} form fields: 200 or 401.</li>
 *   <li>{@code POST /api/logout}: 200.</li>
 *   <li>Every other {@code /api/**} call needs the session; without it the answer is 401, never a redirect.</li>
 *   <li>Changes need the {@code X-XSRF-TOKEN} header, copied from the {@code XSRF-TOKEN} cookie.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService users(AppProperties props) {
        AppProperties.User u = props.user();
        if (u == null || u.name() == null || u.name().isBlank() || u.passwordHash() == null || u.passwordHash().isBlank()) {
            throw new IllegalStateException(
                    "No login set. Set APP_USER_NAME and APP_USER_PASSWORD_HASH (a bcrypt hash of the password).");
        }
        return new InMemoryUserDetailsManager(User.withUsername(u.name()).password(u.passwordHash()).roles("OWNER").build());
    }

    @Bean
    SecurityFilterChain filters(HttpSecurity http) throws Exception {
        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();
        csrfHandler.setCsrfRequestAttributeName(null);
        http
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/login").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .csrf(c -> c
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(csrfHandler)
                        .ignoringRequestMatchers("/api/login"))
                .formLogin(f -> f
                        .loginProcessingUrl("/api/login")
                        .successHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_OK))
                        .failureHandler((req, res, ex) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"error\":\"Wrong name or password.\"}");
                        }))
                .logout(l -> l
                        .logoutUrl("/api/logout")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_OK)))
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"error\":\"Please sign in.\"}");
                }));
        return http.build();
    }
}
