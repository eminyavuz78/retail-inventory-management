# Retail Inventory & POS Management System

A layered, domain-driven **Retail Store Inventory, POS, and FEFO Expiration Management System** built with **Java 21**, **SQLite (JDBC)**, **Maven**, and **JUnit 5**. Designed around real-world supermarket and retail operations, the system enforces `BigDecimal` financial precision, loss-prevention pricing guards, persistent database storage, and automated expiration clearance workflows.

---

## Tech Stack

| Layer / Tool | Technology |
| :--- | :--- |
| **Language** | Java 21 (Records, Pattern Matching, Text Blocks) |
| **Database & Persistence** | SQLite via `sqlite-jdbc` (PreparedStatement, Upsert) |
| **Build & Dependency Management** | Apache Maven |
| **Testing** | JUnit 5 (`maven-surefire-plugin`) |
| **Architecture** | Layered Clean Architecture (`Model` - `Repository` - `Service` - `UI`) |

---

## Key Features

* **Barcode-Based Product Catalog:** Full CRUD support for standard (`Product`) and perishable (`PerishableProduct`) items with category filtering and Turkish-locale-aware (`tr-TR`) name search.
* **Persistent SQLite Storage:** All products, stock updates, price changes, and movement logs are persisted in a local `inventory.db` database via `SqliteInventoryRepository`. On first launch, `SampleDataLoader` automatically seeds the catalog only if the database is empty.
* **FEFO (First Expired, First Out) Management:** Perishable products are tracked and sorted by earliest expiration date first. Expired items are automatically blocked from checkout (`ExpiredProductException`), and near-expiry items can be targeted for bulk clearance markdowns.
* **Loss-Prevention Guards:** Both instant checkout discounts and permanent shelf markdowns validate against unit purchase cost (`isBelowCost`), preventing accidental below-cost sales unless explicitly overridden.
* **Immutable Audit Trail (`StockMovement`):** Every `RESTOCK`, `SALE`, `RETURN`, and `WASTE` operation is logged as an immutable Java `record` with a unique ID, timestamp, unit price, and operator note.
* **Financial & Operational Reporting:** Real-time calculation of total warehouse cost valuation, net sales revenue (gross sales minus returns), waste/spoilage losses, and critical stock alerts.

---

## Architecture

The project follows a decoupled layered architecture built around the **Repository Pattern**:

```text
src/main/java/com/retail/
├── Main.java                                # Application entry point & dependency wiring
└── inventory/
    ├── model/                               # Domain entities (Product, PerishableProduct, StockMovement, Category, MovementType)
    ├── repository/                          # InventoryRepository contract + SqliteInventoryRepository & InMemoryInventoryRepository
    ├── service/                             # InventoryService (core business rules, FEFO, pricing, financial analytics)
    ├── exception/                           # Domain-specific exceptions (ExpiredProduct, InsufficientStock, DuplicateProduct, etc.)
    └── ui/                                  # ConsoleUI interactive menu & SampleDataLoader
```

Separating the `InventoryRepository` interface from its implementations allows the live console application to run on **SQLite (`SqliteInventoryRepository`)** while keeping **JUnit 5** unit tests fast and isolated in memory.

---

## Database Schema (SQLite)

Tables are created automatically on startup if they do not already exist:

* **`products`:** Stores product master data (`barcode` PK, `name`, `category`, `purchase_price`, `sale_price`, `stock_quantity`, `critical_stock_threshold`, nullable `expiration_date`). Monetary values are stored as exact decimal strings to preserve `BigDecimal` precision.
* **`stock_movements`:** Stores immutable audit records (`id` PK, `product_barcode`, `type`, `quantity`, `unit_price`, `timestamp`, `note`).

---

## Getting Started

### Prerequisites
* **JDK 21** or higher
* **Apache Maven 3.8+**

### Clone & Run

```bash
git clone [https://github.com/eminyavuz78/retail-inventory-management.git](https://github.com/eminyavuz78/retail-inventory-management.git)
cd retail-inventory-management
```

**Run unit tests:**
```bash
mvn test
```

**Run the application:**
Open the project in IntelliJ IDEA (or your preferred IDE), let Maven resolve dependencies, and run `com.retail.Main`. On the first run, `inventory.db` will be generated in the project root with initial sample retail data.

---

## Roadmap
* [x] Layered OOP domain model & FEFO expiration engine
* [x] JUnit 5 business rule test suite
* [x] Persistent SQLite (JDBC) storage for products and stock movements
* [ ] Spring Boot REST API & web management panel