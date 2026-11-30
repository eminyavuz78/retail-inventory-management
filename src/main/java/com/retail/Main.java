package com.retail;

import com.retail.inventory.repository.InventoryRepository;
import com.retail.inventory.repository.SqliteInventoryRepository;
import com.retail.inventory.service.InventoryService;
import com.retail.inventory.ui.ConsoleUI;
import com.retail.inventory.ui.SampleDataLoader;

public class Main {
    public static void main(String[] args) {
        InventoryRepository repository = new SqliteInventoryRepository();
        InventoryService service = new InventoryService(repository);

        if (repository.countProducts() == 0) {
            SampleDataLoader.loadDefaultCatalog(service);
        }

        ConsoleUI ui = new ConsoleUI(service);
        ui.start();
    }
}