package com.shop.product;

import jakarta.persistence.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Entity
@Table(name = "products")
class Product {
    @Id
    public Integer id;
    public String name;
    public String description;
    public double price;
    public String image;
    public String category;   // Electronics | Clothes | Slippers
    public String gender;     // Men | Women | Unisex

    protected Product() {}

    Product(int id, String category, String gender, String name, String description, double price, String image) {
        this.id = id;
        this.category = category;
        this.gender = gender;
        this.name = name;
        this.description = description;
        this.price = price;
        this.image = image;
    }
}

@Entity
@Table(name = "cart_items", uniqueConstraints = @UniqueConstraint(columnNames = {"username", "productId"}))
class CartItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public String username;
    public Integer productId;
    public int quantity;

    protected CartItem() {}

    CartItem(String username, int productId, int quantity) {
        this.username = username;
        this.productId = productId;
        this.quantity = quantity;
    }
}

@Entity
@Table(name = "orders")
class CustomerOrder {
    @Id
    public String id;
    public String username;
    public LocalDateTime placedAt;
    public double total;

    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER, orphanRemoval = true)
    @JoinColumn(name = "order_id")
    public List<OrderLine> lines = new ArrayList<>();

    protected CustomerOrder() {}

    CustomerOrder(String id, String username, double total) {
        this.id = id;
        this.username = username;
        this.total = total;
        this.placedAt = LocalDateTime.now();
    }
}

/** Snapshot of a product at the time of purchase. */
@Entity
@Table(name = "order_lines")
class OrderLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Integer productId;
    public String name;
    public String image;
    public double price;
    public int quantity;

    protected OrderLine() {}

    OrderLine(Product p, int quantity) {
        this.productId = p.id;
        this.name = p.name;
        this.image = p.image;
        this.price = p.price;
        this.quantity = quantity;
    }
}

interface ProductRepository extends JpaRepository<Product, Integer> {}

interface CartItemRepository extends JpaRepository<CartItem, Long> {
    List<CartItem> findByUsernameOrderByProductId(String username);
    Optional<CartItem> findByUsernameAndProductId(String username, Integer productId);
    void deleteByUsernameAndProductId(String username, Integer productId);
    void deleteByUsername(String username);
}

interface OrderRepository extends JpaRepository<CustomerOrder, String> {
    List<CustomerOrder> findByUsernameOrderByPlacedAtDesc(String username);
}

@Configuration
class DataSeeder {
    /** Upserts the catalogue on every start, so catalogue changes in code reach the database. */
    @Bean
    CommandLineRunner seedProducts(ProductRepository products) {
        return args -> products.saveAll(List.of(
                // Electronics
                new Product(1, "Electronics", "Unisex", "Wireless Headphones", "Bluetooth over-ear, 30h battery", 2499, "🎧"),
                new Product(2, "Electronics", "Unisex", "Smart Watch", "Fitness tracking & notifications", 3999, "⌚"),
                new Product(3, "Electronics", "Unisex", "Smartphone", "6.5\" AMOLED, 128 GB, 5G", 18999, "📱"),
                new Product(4, "Electronics", "Unisex", "Laptop", "14\" FHD, 16 GB RAM, 512 GB SSD", 54999, "💻"),
                new Product(5, "Electronics", "Unisex", "Bluetooth Speaker", "Portable, waterproof, deep bass", 1799, "🔊"),
                new Product(6, "Electronics", "Unisex", "Digital Camera", "24 MP mirrorless with kit lens", 42999, "📷"),
                new Product(7, "Electronics", "Unisex", "Power Bank", "20000 mAh, fast charging", 1299, "🔋"),
                // Clothes - Men
                new Product(11, "Clothes", "Men", "Men's Formal Shirt", "Slim fit, 100% cotton", 1199, "👔"),
                new Product(12, "Clothes", "Men", "Men's Denim Jeans", "Stretchable, regular fit", 1599, "👖"),
                new Product(13, "Clothes", "Men", "Men's Round-Neck T-Shirt", "Pack of 2, breathable cotton", 799, "👕"),
                new Product(14, "Clothes", "Men", "Men's Winter Jacket", "Padded, water resistant", 2999, "🧥"),
                // Clothes - Women
                new Product(21, "Clothes", "Women", "Women's Summer Dress", "Floral print, A-line", 1499, "👗"),
                new Product(22, "Clothes", "Women", "Women's Silk Saree", "Handwoven with zari border", 3499, "🥻"),
                new Product(23, "Clothes", "Women", "Women's Kurti", "Rayon, straight cut", 899, "👘"),
                new Product(24, "Clothes", "Women", "Women's Top", "Casual, relaxed fit", 699, "👚"),
                // Slippers - Men
                new Product(31, "Slippers", "Men", "Men's Flip-Flops", "Soft rubber, anti-slip", 349, "🩴"),
                new Product(32, "Slippers", "Men", "Men's Leather Sandals", "Genuine leather, cushioned", 1299, "👞"),
                new Product(33, "Slippers", "Men", "Men's Sports Slides", "Lightweight, quick dry", 599, "👟"),
                // Slippers - Women
                new Product(41, "Slippers", "Women", "Women's Flat Slippers", "Embellished, comfy sole", 499, "🥿"),
                new Product(42, "Slippers", "Women", "Women's Heeled Sandals", "Block heel, 2 inch", 1199, "👡"),
                new Product(43, "Slippers", "Women", "Women's Home Slippers", "Fluffy, warm indoor wear", 399, "🩰")));
    }
}
