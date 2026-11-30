package com.retail.inventory.repository;

import com.retail.inventory.model.Category;
import com.retail.inventory.model.MovementType;
import com.retail.inventory.model.PerishableProduct;
import com.retail.inventory.model.Product;
import com.retail.inventory.model.StockMovement;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * SQLite-backed persistent implementation of InventoryRepository.
 * Stores products and stock movements in a local database file so data survives restarts.
 */
public class SqliteInventoryRepository implements InventoryRepository {

    private static final String DEFAULT_DB_URL = "jdbc:sqlite:inventory.db";

    private final String jdbcUrl;

    public SqliteInventoryRepository() {
        this(DEFAULT_DB_URL);
    }

    public SqliteInventoryRepository(String jdbcUrl) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "JDBC URL cannot be null.");
        initializeSchema();
    }

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    private void initializeSchema() {
        String createProductsTable = """
                CREATE TABLE IF NOT EXISTS products (
                    barcode TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    category TEXT NOT NULL,
                    purchase_price TEXT NOT NULL,
                    sale_price TEXT NOT NULL,
                    stock_quantity INTEGER NOT NULL,
                    critical_stock_threshold INTEGER NOT NULL,
                    expiration_date TEXT
                )
                """;

        String createMovementsTable = """
                CREATE TABLE IF NOT EXISTS stock_movements (
                    id TEXT PRIMARY KEY,
                    product_barcode TEXT NOT NULL,
                    type TEXT NOT NULL,
                    quantity INTEGER NOT NULL,
                    unit_price TEXT NOT NULL,
                    timestamp TEXT NOT NULL,
                    note TEXT NOT NULL
                )
                """;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createProductsTable);
            stmt.execute(createMovementsTable);
        } catch (SQLException e) {
            throw new IllegalStateException("Veritabanı tabloları oluşturulamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveProduct(Product product) {
        Objects.requireNonNull(product, "Product cannot be null.");
        String sql = """
                INSERT INTO products (
                    barcode, name, category, purchase_price, sale_price,
                    stock_quantity, critical_stock_threshold, expiration_date
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(barcode) DO UPDATE SET
                    name = excluded.name,
                    category = excluded.category,
                    purchase_price = excluded.purchase_price,
                    sale_price = excluded.sale_price,
                    stock_quantity = excluded.stock_quantity,
                    critical_stock_threshold = excluded.critical_stock_threshold,
                    expiration_date = excluded.expiration_date
                """;

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, product.getBarcode());
            ps.setString(2, product.getName());
            ps.setString(3, product.getCategory().name());
            ps.setString(4, product.getPurchasePrice().toPlainString());
            ps.setString(5, product.getSalePrice().toPlainString());
            ps.setInt(6, product.getStockQuantity());
            ps.setInt(7, product.getCriticalStockThreshold());

            if (product instanceof PerishableProduct perishable) {
                ps.setString(8, perishable.getExpirationDate().toString());
            } else {
                ps.setNull(8, Types.VARCHAR);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Ürün kaydedilemedi [" + product.getBarcode() + "]: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<Product> findByBarcode(String barcode) {
        if (barcode == null || barcode.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM products WHERE barcode = ?";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, barcode.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRowToProduct(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Barkod aranamadı [" + barcode + "]: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsByBarcode(String barcode) {
        if (barcode == null || barcode.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM products WHERE barcode = ? LIMIT 1";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, barcode.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Barkod kontrolü yapılamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean deleteByBarcode(String barcode) {
        if (barcode == null || barcode.isBlank()) {
            return false;
        }
        String sql = "DELETE FROM products WHERE barcode = ?";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, barcode.trim());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Ürün silinemedi [" + barcode + "]: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Product> findAllProducts() {
        String sql = "SELECT * FROM products ORDER BY rowid ASC";
        List<Product> products = new ArrayList<>();

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                products.add(mapRowToProduct(rs));
            }
            return products;
        } catch (SQLException e) {
            throw new IllegalStateException("Ürün listesi okunamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Product> findByCategory(Category category) {
        if (category == null) {
            return List.of();
        }
        String sql = "SELECT * FROM products WHERE category = ? ORDER BY rowid ASC";
        List<Product> products = new ArrayList<>();

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, category.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    products.add(mapRowToProduct(rs));
                }
            }
            return products;
        } catch (SQLException e) {
            throw new IllegalStateException("Kategori ürünleri okunamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public int countProducts() {
        String sql = "SELECT COUNT(*) FROM products";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Ürün sayısı alınamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public List<PerishableProduct> findPerishableProductsSortedByExpiry() {
        String sql = "SELECT * FROM products WHERE expiration_date IS NOT NULL ORDER BY expiration_date ASC, barcode ASC";
        List<PerishableProduct> perishables = new ArrayList<>();

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                perishables.add((PerishableProduct) mapRowToProduct(rs));
            }
            return perishables;
        } catch (SQLException e) {
            throw new IllegalStateException("SKT listesi okunamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<PerishableProduct> findNextExpiringProduct() {
        String sql = "SELECT * FROM products WHERE expiration_date IS NOT NULL ORDER BY expiration_date ASC, barcode ASC LIMIT 1";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return Optional.of((PerishableProduct) mapRowToProduct(rs));
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new IllegalStateException("En yakın SKT ürünü okunamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public void recordMovement(StockMovement movement) {
        Objects.requireNonNull(movement, "StockMovement cannot be null.");
        String sql = """
                INSERT INTO stock_movements (
                    id, product_barcode, type, quantity, unit_price, timestamp, note
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, movement.id());
            ps.setString(2, movement.productBarcode());
            ps.setString(3, movement.type().name());
            ps.setInt(4, movement.quantity());
            ps.setString(5, movement.unitPrice().toPlainString());
            ps.setString(6, movement.timestamp().toString());
            ps.setString(7, movement.note());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Stok hareketi kaydedilemedi: " + e.getMessage(), e);
        }
    }

    @Override
    public List<StockMovement> findAllMovements() {
        String sql = "SELECT * FROM stock_movements ORDER BY rowid ASC";
        List<StockMovement> movements = new ArrayList<>();

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                movements.add(mapRowToMovement(rs));
            }
            return movements;
        } catch (SQLException e) {
            throw new IllegalStateException("Stok hareketleri okunamadı: " + e.getMessage(), e);
        }
    }

    @Override
    public List<StockMovement> findMovementsByBarcode(String barcode) {
        if (barcode == null || barcode.isBlank()) {
            return List.of();
        }
        String sql = "SELECT * FROM stock_movements WHERE product_barcode = ? ORDER BY rowid ASC";
        List<StockMovement> movements = new ArrayList<>();

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, barcode.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    movements.add(mapRowToMovement(rs));
                }
            }
            return movements;
        } catch (SQLException e) {
            throw new IllegalStateException("Barkod hareketleri okunamadı: " + e.getMessage(), e);
        }
    }

    private Product mapRowToProduct(ResultSet rs) throws SQLException {
        String barcode = rs.getString("barcode");
        String name = rs.getString("name");
        Category category = Category.valueOf(rs.getString("category"));
        BigDecimal purchasePrice = new BigDecimal(rs.getString("purchase_price"));
        BigDecimal salePrice = new BigDecimal(rs.getString("sale_price"));
        int stockQuantity = rs.getInt("stock_quantity");
        int criticalStockThreshold = rs.getInt("critical_stock_threshold");
        String expirationDateStr = rs.getString("expiration_date");

        if (expirationDateStr != null && !expirationDateStr.isBlank()) {
            return new PerishableProduct(
                    barcode,
                    name,
                    category,
                    purchasePrice,
                    salePrice,
                    stockQuantity,
                    criticalStockThreshold,
                    LocalDate.parse(expirationDateStr)
            );
        }

        return new Product(
                barcode,
                name,
                category,
                purchasePrice,
                salePrice,
                stockQuantity,
                criticalStockThreshold
        );
    }

    private StockMovement mapRowToMovement(ResultSet rs) throws SQLException {
        return new StockMovement(
                rs.getString("id"),
                rs.getString("product_barcode"),
                MovementType.valueOf(rs.getString("type")),
                rs.getInt("quantity"),
                new BigDecimal(rs.getString("unit_price")),
                LocalDateTime.parse(rs.getString("timestamp")),
                rs.getString("note")
        );
    }
}