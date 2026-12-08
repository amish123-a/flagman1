package com.restaurant.warehouse;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ServerApp {

    // --- Модели данных ---
    static class Product {
        long id; String name; String category;
        Product(long id, String name, String category) { this.id = id; this.name = name; this.category = category; }
    }
    static class Batch {
        long id; long productId; double quantity; LocalDate expirationDate;
        long deliveryId; // Связь с поставкой
        Batch(long id, long productId, double quantity, LocalDate expirationDate, long deliveryId) {
            this.id = id; this.productId = productId; this.quantity = quantity; this.expirationDate = expirationDate; this.deliveryId = deliveryId;
        }
    }
    static class DishIngredient {
        long productId; double amount;
        DishIngredient(long productId, double amount) { this.productId = productId; this.amount = amount; }
    }
    static class Dish {
        long id; String name; List<DishIngredient> ingredients;
        Dish(long id, String name, List<DishIngredient> ingredients) {
            this.id = id; this.name = name; this.ingredients = ingredients;
        }
    }
    static class Delivery {
        long id; String deliveryNumber; LocalDate createdAt;
        Delivery(long id, String deliveryNumber, LocalDate createdAt) {
            this.id = id; this.deliveryNumber = deliveryNumber; this.createdAt = createdAt;
        }
    }
    static class OrderHistory {
        long id; String dishName; int portions; LocalDate date;
        OrderHistory(long id, String dishName, int portions, LocalDate date) {
            this.id = id; this.dishName = dishName; this.portions = portions; this.date = date;
        }
    }

    // --- Хранилища ---
    static List<Product> products = new ArrayList<>();
    static List<Batch> batches = new ArrayList<>();
    static List<Dish> dishes = new ArrayList<>();
    static List<Delivery> deliveries = new ArrayList<>();
    static List<OrderHistory> orderHistory = new ArrayList<>();

    static long batchIdCounter = 1L;
    static long deliveryIdCounter = 1L;
    static long orderIdCounter = 1L;

    // --- Файлы ---
    static final String PRODUCTS_FILE = "products.csv";
    static final String BATCHES_FILE = "batches.csv";
    static final String DISHES_FILE = "dishes.csv";
    static final String DELIVERIES_FILE = "deliveries.csv";
    static final String ORDERS_FILE = "orders.csv";

    public static void main(String[] args) throws IOException {
        loadData();

        if (products.isEmpty()) {
            initDemoData();
            saveData();
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(8087), 0);
        System.out.println("Сервер запущен на порту 8087...");

        server.createContext("/api/products", ServerApp::handleProducts);
        server.createContext("/api/dishes", ServerApp::handleDishes);
        server.createContext("/api/stock", ServerApp::handleStock);
        server.createContext("/api/delivery", ServerApp::handleDelivery);
        server.createContext("/api/deliveries", ServerApp::handleGetDeliveries);
        server.createContext("/api/order", ServerApp::handleOrder);
        server.createContext("/api/orders-history", ServerApp::handleGetOrdersHistory);
        server.createContext("/api/recommendations", ServerApp::handleRecommendations);
        server.createContext("/api/generate", ServerApp::handleGenerate);
        server.createContext("/api/add-product", ServerApp::handleAddProduct);
        server.createContext("/api/add-dish", ServerApp::handleAddDish);
        server.createContext("/api/stop-dishes", ServerApp::handleStopDishes);

        server.setExecutor(null);
        server.start();

        Timer timer = new Timer(true);
        timer.schedule(new TimerTask() {
            @Override
            public void run() { checkExpiredBatches(); }
        }, 0, 60000);
    }

    // --- Демо-данные (15 продуктов, 20 блюд) ---
    private static void initDemoData() {
        products.add(new Product(1L, "Помидор", "Овощи"));
        products.add(new Product(2L, "Огурец", "Овощи"));
        products.add(new Product(3L, "Сыр Моцарелла", "Молочные"));
        products.add(new Product(4L, "Мука", "Бакалея"));
        products.add(new Product(5L, "Курица", "Мясо"));
        products.add(new Product(6L, "Говядина", "Мясо"));
        products.add(new Product(7L, "Лук", "Овощи"));
        products.add(new Product(8L, "Чеснок", "Овощи"));
        products.add(new Product(9L, "Сливки", "Молочные"));
        products.add(new Product(10L, "Масло сливочное", "Молочные"));
        products.add(new Product(11L, "Яйца", "Бакалея"));
        products.add(new Product(12L, "Рис", "Бакалея"));
        products.add(new Product(13L, "Картофель", "Овощи"));
        products.add(new Product(14L, "Морковь", "Овощи"));
        products.add(new Product(15L, "Зелень", "Овощи"));

        dishes.add(new Dish(1L, "Салат Овощной", Arrays.asList(new DishIngredient(1L, 0.15), new DishIngredient(2L, 0.1), new DishIngredient(15L, 0.02))));
        dishes.add(new Dish(2L, "Салат Цезарь", Arrays.asList(new DishIngredient(5L, 0.2), new DishIngredient(1L, 0.1), new DishIngredient(3L, 0.05), new DishIngredient(15L, 0.02))));
        dishes.add(new Dish(3L, "Пицца Маргарита", Arrays.asList(new DishIngredient(4L, 0.3), new DishIngredient(1L, 0.1), new DishIngredient(3L, 0.15))));
        dishes.add(new Dish(4L, "Пицца Пепперони", Arrays.asList(new DishIngredient(4L, 0.3), new DishIngredient(3L, 0.15), new DishIngredient(6L, 0.1))));
        dishes.add(new Dish(5L, "Куриный суп", Arrays.asList(new DishIngredient(5L, 0.15), new DishIngredient(13L, 0.1), new DishIngredient(14L, 0.05), new DishIngredient(7L, 0.05))));
        dishes.add(new Dish(6L, "Борщ", Arrays.asList(new DishIngredient(6L, 0.1), new DishIngredient(13L, 0.1), new DishIngredient(14L, 0.05), new DishIngredient(1L, 0.05))));
        dishes.add(new Dish(7L, "Плов", Arrays.asList(new DishIngredient(12L, 0.15), new DishIngredient(6L, 0.15), new DishIngredient(14L, 0.05), new DishIngredient(7L, 0.05))));
        dishes.add(new Dish(8L, "Картофель фри", Arrays.asList(new DishIngredient(13L, 0.2))));
        dishes.add(new Dish(9L, "Картофельное пюре", Arrays.asList(new DishIngredient(13L, 0.2), new DishIngredient(10L, 0.05), new DishIngredient(9L, 0.05))));
        dishes.add(new Dish(10L, "Омлет", Arrays.asList(new DishIngredient(11L, 0.15), new DishIngredient(9L, 0.05), new DishIngredient(10L, 0.02))));
        dishes.add(new Dish(11L, "Паста Карбонара", Arrays.asList(new DishIngredient(4L, 0.2), new DishIngredient(6L, 0.1), new DishIngredient(11L, 0.05), new DishIngredient(9L, 0.05))));
        dishes.add(new Dish(12L, "Куриные наггетсы", Arrays.asList(new DishIngredient(5L, 0.2), new DishIngredient(4L, 0.05), new DishIngredient(11L, 0.05))));
        dishes.add(new Dish(13L, "Стейк из говядины", Arrays.asList(new DishIngredient(6L, 0.25), new DishIngredient(10L, 0.02), new DishIngredient(8L, 0.01))));
        dishes.add(new Dish(14L, "Рис с овощами", Arrays.asList(new DishIngredient(12L, 0.15), new DishIngredient(14L, 0.05), new DishIngredient(7L, 0.05), new DishIngredient(15L, 0.02))));
        dishes.add(new Dish(15L, "Сырный суп", Arrays.asList(new DishIngredient(3L, 0.1), new DishIngredient(9L, 0.1), new DishIngredient(13L, 0.05))));
        dishes.add(new Dish(16L, "Греческий салат", Arrays.asList(new DishIngredient(1L, 0.15), new DishIngredient(2L, 0.1), new DishIngredient(3L, 0.05), new DishIngredient(7L, 0.05))));
        dishes.add(new Dish(17L, "Чесночный хлеб", Arrays.asList(new DishIngredient(4L, 0.2), new DishIngredient(10L, 0.05), new DishIngredient(8L, 0.02))));
        dishes.add(new Dish(18L, "Куриное филе на гриле", Arrays.asList(new DishIngredient(5L, 0.2), new DishIngredient(8L, 0.01), new DishIngredient(15L, 0.01))));
        dishes.add(new Dish(19L, "Морковный салат", Arrays.asList(new DishIngredient(14L, 0.15), new DishIngredient(8L, 0.01))));
        dishes.add(new Dish(20L, "Овощное рагу", Arrays.asList(new DishIngredient(13L, 0.1), new DishIngredient(14L, 0.1), new DishIngredient(1L, 0.05), new DishIngredient(7L, 0.05))));
    }

    // --- Обработчики ---

    private static void handleProducts(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            json.append(String.format("{\"id\":%d,\"name\":\"%s\",\"category\":\"%s\"}", p.id, p.name, p.category));
            if (i < products.size() - 1) json.append(",");
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleDishes(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < dishes.size(); i++) {
            Dish d = dishes.get(i);
            json.append(String.format("{\"id\":%d,\"name\":\"%s\",\"ingredients\":[", d.id, d.name));

            for (int j = 0; j < d.ingredients.size(); j++) {
                DishIngredient ing = d.ingredients.get(j);
                double available = batches.stream().filter(b -> b.productId == ing.productId).mapToDouble(b -> b.quantity).sum();
                boolean enough = available >= ing.amount;
                String prodName = products.stream().filter(p -> p.id == ing.productId).findFirst().map(p -> p.name).orElse("Неизвестно");
                prodName = prodName.replace("\"", "\\\"");

                json.append(String.format(Locale.US, "{\"productName\":\"%s\",\"amount\":%.2f,\"enough\":%b}", prodName, ing.amount, enough));
                if (j < d.ingredients.size() - 1) json.append(",");
            }
            json.append("]}");
            if (i < dishes.size() - 1) json.append(",");
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleStock(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            double totalQty = batches.stream().filter(b -> b.productId == p.id).mapToDouble(b -> b.quantity).sum();

            json.append(String.format(Locale.US, "{\"productId\":%d,\"productName\":\"%s\",\"category\":\"%s\",\"totalQuantity\":%.2f,\"batches\":[", p.id, p.name, p.category, totalQty));

            List<Batch> pBatches = batches.stream().filter(b -> b.productId == p.id).collect(Collectors.toList());
            for (int j = 0; j < pBatches.size(); j++) {
                Batch b = pBatches.get(j);
                json.append(String.format(Locale.US, "{\"quantity\":%.2f,\"expiration\":\"%s\"}", b.quantity, b.expirationDate.toString()));
                if (j < pBatches.size() - 1) json.append(",");
            }
            json.append("]}");
            if (i < products.size() - 1) json.append(",");
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleDelivery(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        if (exchange.getRequestMethod().equals("POST")) {
            try {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String deliveryNumber = extractJsonValue(body, "deliveryNumber");
                long productId = Long.parseLong(extractJsonValue(body, "productId"));
                double quantity = Double.parseDouble(extractJsonValue(body, "quantity"));
                String expDateStr = extractJsonValue(body, "expirationDate");
                LocalDate expDate = LocalDate.parse(expDateStr);

                Delivery newDelivery = new Delivery(deliveryIdCounter++, deliveryNumber, LocalDate.now());
                deliveries.add(newDelivery);

                // Привязываем партию к поставке
                batches.add(new Batch(batchIdCounter++, productId, quantity, expDate, newDelivery.id));

                saveData();
                sendResponse(exchange, 200, "{\"message\":\"Поставка принята\"}");
            } catch (Exception e) {
                e.printStackTrace();
                sendResponse(exchange, 500, "{\"error\":\"Ошибка сервера\"}");
            }
        }
    }

    private static void handleGetDeliveries(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < deliveries.size(); i++) {
            Delivery d = deliveries.get(i);

            // Ищем продукты, привязанные к этой поставке
            String items = batches.stream()
                    .filter(b -> b.deliveryId == d.id)
                    .map(b -> products.stream().filter(p -> p.id == b.productId).findFirst().map(p -> p.name).orElse(""))
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .collect(Collectors.joining(", "));

            if (items.isEmpty()) items = "Нет данных";

            json.append(String.format("{\"id\":%d,\"number\":\"%s\",\"date\":\"%s\",\"items\":\"%s\"}",
                    d.id, d.deliveryNumber, d.createdAt.toString(), items));

            if (i < deliveries.size() - 1) json.append(",");
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleGetOrdersHistory(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < orderHistory.size(); i++) {
            OrderHistory o = orderHistory.get(i);
            json.append(String.format("{\"id\":%d,\"dishName\":\"%s\",\"portions\":%d,\"date\":\"%s\"}",
                    o.id, o.dishName, o.portions, o.date.toString()));
            if (i < orderHistory.size() - 1) json.append(",");
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleOrder(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        if (exchange.getRequestMethod().equals("POST")) {
            try {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                long dishId = Long.parseLong(extractJsonValue(body, "dishId"));
                int portions = Integer.parseInt(extractJsonValue(body, "portions"));

                Dish dish = dishes.stream().filter(d -> d.id == dishId).findFirst().orElse(null);
                if (dish == null) {
                    sendResponse(exchange, 404, "{\"error\":\"Блюдо не найдено\"}");
                    return;
                }

                for (DishIngredient ing : dish.ingredients) {
                    double needed = ing.amount * portions;
                    double available = batches.stream().filter(b -> b.productId == ing.productId).mapToDouble(b -> b.quantity).sum();
                    if (available < needed) {
                        String pName = products.stream().filter(p -> p.id == ing.productId).findFirst().map(p -> p.name).orElse("Неизвестный продукт");
                        sendResponse(exchange, 400, String.format(Locale.US, "{\"error\":\"Не хватает продукта: %s. Нужно: %.2f, Есть: %.2f\"}", pName, needed, available));
                        return;
                    }
                }

                for (DishIngredient ing : dish.ingredients) {
                    double needed = ing.amount * portions;
                    List<Batch> prodBatches = batches.stream()
                            .filter(b -> b.productId == ing.productId && b.quantity > 0)
                            .sorted(Comparator.comparing(b -> b.expirationDate))
                            .collect(Collectors.toList());

                    for (Batch b : prodBatches) {
                        if (needed <= 0) break;
                        if (b.quantity >= needed) {
                            b.quantity -= needed;
                            needed = 0;
                        } else {
                            needed -= b.quantity;
                            b.quantity = 0;
                        }
                    }
                }

                orderHistory.add(new OrderHistory(orderIdCounter++, dish.name, portions, LocalDate.now()));
                saveData();
                sendResponse(exchange, 200, "{\"success\":\"Заказ оформлен, продукты списаны по FEFO\"}");
            } catch (Exception e) {
                e.printStackTrace();
                sendResponse(exchange, 500, "{\"error\":\"Ошибка при создании заказа\"}");
            }
        }
    }

    private static void handleRecommendations(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        LocalDate warningDate = LocalDate.now().plusDays(3);
        Set<String> recommendedDishes = new LinkedHashSet<>();

        for (Batch b : batches) {
            if (b.expirationDate.isBefore(warningDate) && b.quantity > 0) {
                for (Dish d : dishes) {
                    for (DishIngredient ing : d.ingredients) {
                        if (ing.productId == b.productId) recommendedDishes.add(d.name);
                    }
                }
            }
        }

        StringBuilder json = new StringBuilder("[");
        int i = 0;
        for (String dishName : recommendedDishes) {
            json.append(String.format("\"%s\"", dishName));
            if (i < recommendedDishes.size() - 1) json.append(",");
            i++;
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleStopDishes(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }

        StringBuilder json = new StringBuilder("[");
        int count = 0;

        for (Dish d : dishes) {
            boolean isAvailable = true;
            for (DishIngredient ing : d.ingredients) {
                double available = batches.stream().filter(b -> b.productId == ing.productId).mapToDouble(b -> b.quantity).sum();
                if (available < ing.amount) {
                    isAvailable = false;
                    break;
                }
            }
            if (!isAvailable) {
                if (count > 0) json.append(",");
                json.append(String.format("\"%s\"", d.name));
                count++;
            }
        }
        json.append("]");
        sendResponse(exchange, 200, json.toString());
    }

    private static void handleGenerate(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        Random rand = new Random();
        for (int i = 0; i < 3; i++) {
            long prodId = (long) (rand.nextInt(Math.max(1, products.size())) + 1);
            double qty = 5 + rand.nextInt(20);
            int days = 1 + rand.nextInt(10);

            Delivery newDel = new Delivery(deliveryIdCounter++, "AUTO-" + (1000 + rand.nextInt(9000)), LocalDate.now());
            deliveries.add(newDel);

            batches.add(new Batch(batchIdCounter++, prodId, qty, LocalDate.now().plusDays(days), newDel.id));
        }
        saveData();
        sendResponse(exchange, 200, "{\"message\":\"Сгенерировано 3 случайные поставки\"}");
    }

    private static void handleAddProduct(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        if (exchange.getRequestMethod().equals("POST")) {
            try {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String name = extractJsonValue(body, "name");
                String category = extractJsonValue(body, "category");

                boolean exists = products.stream().anyMatch(p -> p.name.equalsIgnoreCase(name));
                if (exists) {
                    sendResponse(exchange, 400, "{\"error\":\"Такой продукт уже есть\"}");
                    return;
                }

                long newId = (long) (products.size() + 1);
                products.add(new Product(newId, name, category));
                saveData();
                sendResponse(exchange, 200, "{\"message\":\"Продукт добавлен\"}");
            } catch (Exception e) {
                sendResponse(exchange, 500, "{\"error\":\"Ошибка сервера\"}");
            }
        }
    }

    private static void handleAddDish(HttpExchange exchange) throws IOException {
        if (exchange.getRequestMethod().equals("OPTIONS")) { handleOptions(exchange); return; }
        if (exchange.getRequestMethod().equals("POST")) {
            try {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String dishName = extractJsonValue(body, "name");
                String ingredientsStr = extractJsonValue(body, "ingredients");

                List<DishIngredient> newIngredients = new ArrayList<>();
                if (!ingredientsStr.isEmpty()) {
                    String[] parts = ingredientsStr.split(",");
                    for (String part : parts) {
                        String[] kv = part.split(":");
                        if (kv.length == 2) {
                            long prodId = Long.parseLong(kv[0].trim());
                            double amount = Double.parseDouble(kv[1].trim());
                            newIngredients.add(new DishIngredient(prodId, amount));
                        }
                    }
                }

                long newId = (long) (dishes.size() + 1);
                dishes.add(new Dish(newId, dishName, newIngredients));
                saveData();
                sendResponse(exchange, 200, "{\"message\":\"Блюдо добавлено\"}");
            } catch (Exception e) {
                e.printStackTrace();
                sendResponse(exchange, 500, "{\"error\":\"Ошибка сервера при добавлении блюда\"}");
            }
        }
    }

    // --- Вспомогательные методы ---
    private static String extractJsonValue(String json, String key) {
        String searchKey = "\"" + key + "\":";
        int start = json.indexOf(searchKey) + searchKey.length();
        int end = json.indexOf(",", start);
        if (end == -1) end = json.indexOf("}", start);
        return json.substring(start, end).replace("\"", "").trim();
    }

    private static void sendResponse(HttpExchange exchange, int statusCode, String response) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
    }

    private static void handleOptions(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        exchange.sendResponseHeaders(204, -1);
    }

    private static void checkExpiredBatches() {
        LocalDate today = LocalDate.now();
        boolean changed = false;
        for (Batch b : batches) {
            if (b.expirationDate.isBefore(today) && b.quantity > 0) {
                b.quantity = 0;
                changed = true;
            }
        }
        if (changed) saveData();
    }

    // --- Работа с файлами ---
    private static void saveData() {
        try {
            try (PrintWriter out = new PrintWriter(new FileWriter(PRODUCTS_FILE))) {
                for (Product p : products) out.println(p.id + "," + p.name + "," + p.category);
            }
            try (PrintWriter out = new PrintWriter(new FileWriter(BATCHES_FILE))) {
                // ДОБАВИЛИ deliveryId в конец
                for (Batch b : batches) out.println(b.id + "," + b.productId + "," + b.quantity + "," + b.expirationDate.toString() + "," + b.deliveryId);
            }
            try (PrintWriter out = new PrintWriter(new FileWriter(DISHES_FILE))) {
                for (Dish d : dishes) {
                    StringBuilder ings = new StringBuilder();
                    for (DishIngredient ing : d.ingredients) {
                        if (ings.length() > 0) ings.append(",");
                        ings.append(ing.productId).append(":").append(ing.amount);
                    }
                    out.println(d.id + "," + d.name + "," + ings.toString());
                }
            }
            try (PrintWriter out = new PrintWriter(new FileWriter(DELIVERIES_FILE))) {
                for (Delivery d : deliveries) out.println(d.id + "," + d.deliveryNumber + "," + d.createdAt.toString());
            }
            try (PrintWriter out = new PrintWriter(new FileWriter(ORDERS_FILE))) {
                for (OrderHistory o : orderHistory) out.println(o.id + "," + o.dishName + "," + o.portions + "," + o.date.toString());
            }
        } catch (IOException e) { System.out.println("Ошибка при сохранении: " + e.getMessage()); }
    }

    private static void loadData() {
        try {
            if (Files.exists(Paths.get(PRODUCTS_FILE))) {
                try (Stream<String> lines = Files.lines(Paths.get(PRODUCTS_FILE))) {
                    lines.forEach(line -> {
                        String[] parts = line.split(",");
                        if (parts.length == 3) products.add(new Product(Long.parseLong(parts[0]), parts[1], parts[2]));
                    });
                }
            }
            if (Files.exists(Paths.get(BATCHES_FILE))) {
                try (Stream<String> lines = Files.lines(Paths.get(BATCHES_FILE))) {
                    lines.forEach(line -> {
                        String[] parts = line.split(",");
                        if (parts.length == 5) { // Теперь 5 полей
                            batches.add(new Batch(Long.parseLong(parts[0]), Long.parseLong(parts[1]),
                                    Double.parseDouble(parts[2]), LocalDate.parse(parts[3]), Long.parseLong(parts[4])));
                            long id = Long.parseLong(parts[0]);
                            if (id >= batchIdCounter) batchIdCounter = id + 1;
                        }
                    });
                }
            }
            if (Files.exists(Paths.get(DISHES_FILE))) {
                try (Stream<String> lines = Files.lines(Paths.get(DISHES_FILE))) {
                    lines.forEach(line -> {
                        String[] parts = line.split(",", 3);
                        if (parts.length >= 2) {
                            List<DishIngredient> ings = new ArrayList<>();
                            if (parts.length == 3 && !parts[2].isEmpty()) {
                                String[] ingPairs = parts[2].split(",");
                                for (String pair : ingPairs) {
                                    String[] kv = pair.split(":");
                                    if (kv.length == 2) ings.add(new DishIngredient(Long.parseLong(kv[0]), Double.parseDouble(kv[1])));
                                }
                            }
                            dishes.add(new Dish(Long.parseLong(parts[0]), parts[1], ings));
                        }
                    });
                }
            }
            if (Files.exists(Paths.get(DELIVERIES_FILE))) {
                try (Stream<String> lines = Files.lines(Paths.get(DELIVERIES_FILE))) {
                    lines.forEach(line -> {
                        String[] parts = line.split(",");
                        if (parts.length == 3) {
                            deliveries.add(new Delivery(Long.parseLong(parts[0]), parts[1], LocalDate.parse(parts[2])));
                            long id = Long.parseLong(parts[0]);
                            if (id >= deliveryIdCounter) deliveryIdCounter = id + 1;
                        }
                    });
                }
            }
            if (Files.exists(Paths.get(ORDERS_FILE))) {
                try (Stream<String> lines = Files.lines(Paths.get(ORDERS_FILE))) {
                    lines.forEach(line -> {
                        String[] parts = line.split(",");
                        if (parts.length == 4) {
                            orderHistory.add(new OrderHistory(Long.parseLong(parts[0]), parts[1], Integer.parseInt(parts[2]), LocalDate.parse(parts[3])));
                            long id = Long.parseLong(parts[0]);
                            if (id >= orderIdCounter) orderIdCounter = id + 1;
                        }
                    });
                }
            }
        } catch (Exception e) { System.out.println("Данные не загружены."); }
    }
}