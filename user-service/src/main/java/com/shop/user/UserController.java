package com.shop.user;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * User service: signup, login/logout, token validation and account details.
 * Users (BCrypt-hashed passwords) and session tokens are stored in Postgres (userdb).
 */
@RestController
@RequestMapping("/api")
public class UserController {

    record LoginRequest(String username, String password) {}
    record SignupRequest(String username, String password, String fullName, String email, String phone, String address) {}

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordEncoder encoder;

    public UserController(UserRepository users, SessionRepository sessions, PasswordEncoder encoder) {
        this.users = users;
        this.sessions = sessions;
        this.encoder = encoder;
    }

    @PostMapping("/auth/signup")
    public ResponseEntity<?> signup(@RequestBody SignupRequest req) {
        String username = trim(req.username()).toLowerCase();
        String email = trim(req.email()).toLowerCase();
        String fullName = trim(req.fullName());
        String phone = trim(req.phone());
        String address = trim(req.address());

        if (!username.matches("[a-z0-9_.]{3,20}"))
            return bad("Username must be 3-20 characters: letters, numbers, _ or .");
        if (req.password() == null || req.password().length() < 6)
            return bad("Password must be at least 6 characters");
        if (fullName.isEmpty()) return bad("Full name is required");
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) return bad("Enter a valid email address");
        if (!phone.isEmpty() && !phone.matches("[0-9+\\- ]{7,15}")) return bad("Enter a valid phone number");

        if (users.existsById(username))
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Username is already taken"));
        if (users.existsByEmailIgnoreCase(email))
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "An account with this email already exists"));

        users.save(new AppUser(username, encoder.encode(req.password()), fullName, email, phone, address));
        Session s = sessions.save(new Session(UUID.randomUUID().toString(), username));
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("token", s.token, "username", username));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req) {
        Optional<AppUser> u = users.findById(trim(req.username()).toLowerCase());
        if (u.isEmpty() || req.password() == null || !encoder.matches(req.password(), u.get().password)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid username or password"));
        }
        Session s = sessions.save(new Session(UUID.randomUUID().toString(), u.get().username));
        return ResponseEntity.ok(Map.of("token", s.token, "username", s.username));
    }

    @PostMapping("/auth/logout")
    public Map<String, String> logout(@RequestHeader(value = "Authorization", required = false) String auth) {
        if (auth != null) sessions.deleteById(strip(auth));
        return Map.of("status", "logged out");
    }

    /** Used by other services (product-service) to validate a token. */
    @GetMapping("/auth/validate")
    public ResponseEntity<?> validate(@RequestHeader(value = "Authorization", required = false) String auth) {
        return currentUser(auth)
                .<ResponseEntity<?>>map(name -> ResponseEntity.ok(Map.of("username", name)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid token")));
    }

    @GetMapping("/account")
    public ResponseEntity<?> account(@RequestHeader(value = "Authorization", required = false) String auth) {
        return currentUser(auth).flatMap(users::findById)
                .<ResponseEntity<?>>map(u -> {
                    Map<String, Object> body = new HashMap<>();
                    body.put("username", u.username);
                    body.put("fullName", u.fullName);
                    body.put("email", u.email);
                    body.put("phone", u.phone);
                    body.put("address", u.address);
                    body.put("memberSince", u.createdAt);
                    return ResponseEntity.ok(body);
                })
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not logged in")));
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "user-service");
    }

    private Optional<String> currentUser(String auth) {
        if (auth == null) return Optional.empty();
        return sessions.findById(strip(auth)).map(s -> s.username);
    }

    private static ResponseEntity<?> bad(String msg) {
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String strip(String auth) {
        return auth.startsWith("Bearer ") ? auth.substring(7) : auth;
    }
}
