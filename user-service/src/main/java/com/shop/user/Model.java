package com.shop.user;

import jakarta.persistence.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
class AppUser {
    @Id
    public String username;
    public String password;      // BCrypt hash
    public String fullName;
    public String email;
    public String phone;
    public String address;
    public LocalDateTime createdAt;

    protected AppUser() {}

    AppUser(String username, String passwordHash, String fullName, String email, String phone, String address) {
        this.username = username;
        this.password = passwordHash;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.createdAt = LocalDateTime.now();
    }
}

@Entity
@Table(name = "sessions")
class Session {
    @Id
    public String token;
    public String username;
    public LocalDateTime createdAt;

    protected Session() {}

    Session(String token, String username) {
        this.token = token;
        this.username = username;
        this.createdAt = LocalDateTime.now();
    }
}

interface UserRepository extends JpaRepository<AppUser, String> {
    boolean existsByEmailIgnoreCase(String email);
}

interface SessionRepository extends JpaRepository<Session, String> {}

@Configuration
class UserConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Ensures the demo account exists and that its password is stored hashed. */
    @Bean
    CommandLineRunner seedUsers(UserRepository users, PasswordEncoder encoder) {
        return args -> {
            AppUser admin = users.findById("admin").orElse(null);
            if (admin == null) {
                users.save(new AppUser("admin", encoder.encode("admin123"), "Demo Shopper",
                        "demo@bloomcart.local", "9999999999", "221B Baker Street, Chennai"));
            } else if (!admin.password.startsWith("$2")) {   // migrate plain-text password from v1
                admin.password = encoder.encode(admin.password);
                if (admin.createdAt == null) admin.createdAt = LocalDateTime.now();
                users.save(admin);
            }
        };
    }
}
