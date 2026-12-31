package com.agrilink.service.impl;

import com.agrilink.entity.auth.User;
import com.agrilink.entity.order.Order;
import com.agrilink.entity.order.OrderItem;
import com.agrilink.entity.product.Product;
import com.agrilink.enums.RoleType;
import com.agrilink.repository.OrderRepository;
import com.agrilink.repository.ProductRepository;
import com.agrilink.repository.UserRepository;
import com.agrilink.service.Sales;
import com.agrilink.service.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

/** Figures behind the analytics and reports pages, all computed from stored orders and users. */
@Service
@RequiredArgsConstructor
public class AdminInsightsService {

    private static final int MONTHS = 6;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final SettingsService settingsService;

    public Map<String, Object> analytics() {
        List<Order> orders = orderRepository.findAll();
        List<Order> delivered = orders.stream().filter(Sales::isDelivered).toList();
        List<User> users = userRepository.findAll();
        Map<String, User> usersById = users.stream().filter(u -> u.getId() != null)
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        double rate = settingsService.current().getCommission();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("monthly", monthlySales(delivered));
        data.put("categories", categories(delivered));
        data.put("sales", lastThirtyDays(orders, rate));
        data.put("settlements", settlements(delivered, usersById, rate));
        data.put("topCustomers", topCustomers(orders, usersById));
        data.put("growth", growth(users));
        return data;
    }

    private static List<YearMonth> recentMonths() {
        YearMonth now = YearMonth.now();
        List<YearMonth> months = new ArrayList<>();
        for (int back = MONTHS - 1; back >= 0; back--) {
            months.add(now.minusMonths(back));
        }
        return months;
    }

    private static boolean isIn(Instant when, YearMonth month) {
        return when != null && YearMonth.from(when.atZone(ZoneId.systemDefault())).equals(month);
    }

    private static String label(YearMonth month) {
        return month.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + month.getYear();
    }

    private List<Map<String, Object>> monthlySales(List<Order> delivered) {
        return recentMonths().stream().map(month -> Map.<String, Object>of(
                "month", label(month),
                "total", Sales.round(delivered.stream()
                        .filter(order -> isIn(Sales.completedAt(order), month))
                        .mapToDouble(Order::getTotal).sum())))
                .toList();
    }

    private List<Map<String, Object>> categories(List<Order> delivered) {
        Map<String, String> categoryByProduct = productRepository.findAll().stream()
                .filter(p -> p.getId() != null && p.getCategory() != null)
                .collect(Collectors.toMap(Product::getId, Product::getCategory, (a, b) -> a));
        Map<String, Double> totals = new HashMap<>();
        for (Order order : delivered) {
            if (order.getItems() == null) continue;
            for (OrderItem item : order.getItems()) {
                String category = categoryByProduct.getOrDefault(item.getProductId(), "Other");
                totals.merge(category, item.getPrice() * item.getQuantity(), Double::sum);
            }
        }
        double all = totals.values().stream().mapToDouble(Double::doubleValue).sum();
        return totals.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(entry -> Map.<String, Object>of(
                        "category", entry.getKey(),
                        "total", Sales.round(entry.getValue()),
                        "percent", all == 0 ? 0 : Math.round(entry.getValue() * 100 / all)))
                .toList();
    }

    private Map<String, Object> lastThirtyDays(List<Order> orders, double rate) {
        Instant from = Sales.daysAgo(30);
        return Map.of(
                "gross", Sales.since(orders, from, Order::getTotal),
                "commission", Sales.since(orders, from, order -> Sales.goodsValue(order) * rate / 100),
                "commissionRate", rate,
                "completedOrders", orders.stream().filter(Sales::isDelivered)
                        .filter(o -> Sales.completedAt(o) != null && !Sales.completedAt(o).isBefore(from)).count(),
                "cancelledOrders", orders.stream().filter(Sales::isCancelled)
                        .filter(o -> o.getCreatedAt() != null && !o.getCreatedAt().isBefore(from)).count());
    }

    private List<Map<String, Object>> settlements(List<Order> delivered, Map<String, User> users, double rate) {
        Map<String, Double> gross = delivered.stream().filter(o -> o.getFarmerId() != null)
                .collect(Collectors.groupingBy(Order::getFarmerId, Collectors.summingDouble(Sales::goodsValue)));
        return gross.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(entry -> {
                    User farmer = users.get(entry.getKey());
                    double commission = Sales.round(entry.getValue() * rate / 100);
                    return Map.<String, Object>of(
                            "farmerId", entry.getKey(),
                            "name", farmer != null ? Objects.toString(farmer.getName(), "") : "Removed farmer",
                            "farmName", farmer != null ? Objects.toString(farmer.getFarmName(), "") : "",
                            "gross", Sales.round(entry.getValue()),
                            "commission", commission,
                            "net", Sales.round(entry.getValue() - commission));
                })
                .toList();
    }

    private List<Map<String, Object>> topCustomers(List<Order> orders, Map<String, User> users) {
        Map<String, Long> counts = orders.stream().filter(o -> o.getUserId() != null && !Sales.isCancelled(o))
                .collect(Collectors.groupingBy(Order::getUserId, Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .map(entry -> Map.<String, Object>of(
                        "name", users.containsKey(entry.getKey())
                                ? Objects.toString(users.get(entry.getKey()).getName(), "") : "Removed customer",
                        "orders", entry.getValue()))
                .toList();
    }

    private List<Map<String, Object>> growth(List<User> users) {
        return recentMonths().stream().map(month -> {
            List<User> joined = users.stream().filter(u -> isIn(u.getCreatedAt(), month)).toList();
            return Map.<String, Object>of(
                    "month", label(month),
                    "customers", joined.stream().filter(u -> u.getRole() == RoleType.CUSTOMER).count(),
                    "farmers", joined.stream().filter(u -> u.getRole() == RoleType.FARMER).count(),
                    "delivery", joined.stream().filter(u -> u.getRole() == RoleType.DELIVERY).count());
        }).toList();
    }
}
