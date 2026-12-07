package com.shop.product;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Product service: catalogue, cart and orders, stored in Postgres (productdb).
 * Every cart/order call validates the caller's token with user-service (service-to-service REST call).
 */
@RestController
@RequestMapping("/api")
public class ProductController {

    // ---- API response shapes ----
    record ProductDto(int id, String name, String description, double price, String image, String category, String gender) {
        static ProductDto of(Product p) {
            return new ProductDto(p.id, p.name, p.description, p.price, p.image, p.category, p.gender);
        }
    }
    record CartLine(ProductDto product, int quantity) {}
    record CartView(List<CartLine> items, double total) {}
    record OrderView(String id, LocalDateTime placedAt, List<CartLine> items, double total) {}
    record AddToCart(int productId, int quantity) {}

    private final ProductRepository products;
    private final CartItemRepository cart;
    private final OrderRepository orders;
    private final RestClient userService;

    public ProductController(ProductRepository products, CartItemRepository cart, OrderRepository orders,
                             @Value("${user-service.url}") String userServiceUrl) {
        this.products = products;
        this.cart = cart;
        this.orders = orders;
        this.userService = RestClient.create(userServiceUrl);
    }

    /** Optional filters: ?category=Electronics|Clothes|Slippers  &gender=Men|Women  &q=search text */
    @GetMapping("/products")
    public List<ProductDto> products(@RequestParam(required = false) String category,
                                     @RequestParam(required = false) String gender,
                                     @RequestParam(required = false) String q) {
        return products.findAll().stream()
                .filter(p -> category == null || category.isBlank() || category.equalsIgnoreCase(p.category))
                .filter(p -> gender == null || gender.isBlank() || gender.equalsIgnoreCase(p.gender))
                .filter(p -> q == null || q.isBlank() || p.name.toLowerCase().contains(q.toLowerCase().trim()))
                .sorted(Comparator.comparing(p -> p.id))
                .map(ProductDto::of).toList();
    }

    @GetMapping("/cart")
    public ResponseEntity<?> cart(@RequestHeader(value = "Authorization", required = false) String auth) {
        String user = authenticate(auth);
        if (user == null) return unauthorized();
        return ResponseEntity.ok(cartView(user));
    }

    @PostMapping("/cart")
    @Transactional
    public ResponseEntity<?> add(@RequestHeader(value = "Authorization", required = false) String auth,
                                 @RequestBody AddToCart req) {
        String user = authenticate(auth);
        if (user == null) return unauthorized();
        if (!products.existsById(req.productId())) return ResponseEntity.badRequest().body(Map.of("error", "Unknown product"));
        int qty = req.quantity() <= 0 ? 1 : req.quantity();
        CartItem item = cart.findByUsernameAndProductId(user, req.productId())
                .orElseGet(() -> new CartItem(user, req.productId(), 0));
        item.quantity += qty;
        cart.save(item);
        return ResponseEntity.ok(cartView(user));
    }

    @DeleteMapping("/cart/{productId}")
    @Transactional
    public ResponseEntity<?> remove(@RequestHeader(value = "Authorization", required = false) String auth,
                                    @PathVariable int productId) {
        String user = authenticate(auth);
        if (user == null) return unauthorized();
        cart.deleteByUsernameAndProductId(user, productId);
        return ResponseEntity.ok(cartView(user));
    }

    @PostMapping("/cart/checkout")
    @Transactional
    public ResponseEntity<?> checkout(@RequestHeader(value = "Authorization", required = false) String auth) {
        String user = authenticate(auth);
        if (user == null) return unauthorized();
        List<CartItem> items = cart.findByUsernameOrderByProductId(user);
        if (items.isEmpty()) return ResponseEntity.badRequest().body(Map.of("error", "Cart is empty"));

        String id = "BC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        CustomerOrder order = new CustomerOrder(id, user, 0);
        for (CartItem ci : items) {
            products.findById(ci.productId).ifPresent(p -> order.lines.add(new OrderLine(p, ci.quantity)));
        }
        order.total = order.lines.stream().mapToDouble(l -> l.price * l.quantity).sum();
        orders.save(order);
        cart.deleteByUsername(user);
        return ResponseEntity.ok(orderView(order));
    }

    @GetMapping("/orders")
    public ResponseEntity<?> orders(@RequestHeader(value = "Authorization", required = false) String auth) {
        String user = authenticate(auth);
        if (user == null) return unauthorized();
        return ResponseEntity.ok(orders.findByUsernameOrderByPlacedAtDesc(user).stream().map(this::orderView).toList());
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "product-service");
    }

    // ---- helpers ----

    private CartView cartView(String user) {
        List<CartLine> lines = new ArrayList<>();
        for (CartItem ci : cart.findByUsernameOrderByProductId(user)) {
            products.findById(ci.productId).ifPresent(p -> lines.add(new CartLine(ProductDto.of(p), ci.quantity)));
        }
        double total = lines.stream().mapToDouble(l -> l.product().price() * l.quantity()).sum();
        return new CartView(lines, total);
    }

    private OrderView orderView(CustomerOrder o) {
        List<CartLine> lines = o.lines.stream()
                .map(l -> new CartLine(new ProductDto(l.productId, l.name, "", l.price, l.image, null, null), l.quantity))
                .toList();
        return new OrderView(o.id, o.placedAt, lines, o.total);
    }

    /** Asks user-service who owns this token. Returns null if invalid. */
    @SuppressWarnings("unchecked")
    private String authenticate(String auth) {
        if (auth == null) return null;
        try {
            Map<String, String> body = userService.get().uri("/api/auth/validate")
                    .header("Authorization", auth).retrieve().body(Map.class);
            return body == null ? null : body.get("username");
        } catch (RestClientException e) {
            return null;
        }
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not logged in"));
    }
}
