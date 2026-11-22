package org.se.mealbridge.configs;

import org.se.mealbridge.entity.AdminEntity;
import org.se.mealbridge.repository.AdminRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * /api/admin/register now requires an existing admin, so the very first admin is created here
 * from the ADMIN_USERNAME / ADMIN_PASSWORD environment variables (skipped when unset).
 */
@Configuration
public class AdminBootstrap {

    @Bean
    CommandLineRunner createInitialAdmin(AdminRepository adminRepository,
                                         PasswordEncoder passwordEncoder,
                                         @Value("${app.admin.username:}") String username,
                                         @Value("${app.admin.password:}") String password) {
        return args -> {
            if (username.isBlank() || password.isBlank()) return;
            if (adminRepository.findByUserName(username).isPresent()) return;

            AdminEntity admin = new AdminEntity();
            admin.setUserName(username);
            admin.setPassword(passwordEncoder.encode(password));
            admin.setRole("admin");
            adminRepository.save(admin);
        };
    }
}
