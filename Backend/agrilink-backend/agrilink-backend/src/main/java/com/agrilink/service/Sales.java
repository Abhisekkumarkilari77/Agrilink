package com.agrilink.service;

import com.agrilink.entity.order.Order;
import com.agrilink.enums.OrderStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** How money is counted, shared by admin reports and by farmer and delivery earnings. */
public final class Sales {

    private Sales() {
    }

    public static boolean isDelivered(Order order) {
        return order.getStatus() == OrderStatus.DELIVERED;
    }

    public static boolean isCancelled(Order order) {
        return order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.REJECTED;
    }

    /** Value of the goods, without the delivery charge. */
    public static double goodsValue(Order order) {
        if (order.getItems() == null) {
            return 0;
        }
        return order.getItems().stream().mapToDouble(item -> item.getPrice() * item.getQuantity()).sum();
    }

    /** When a delivered order was completed. */
    public static Instant completedAt(Order order) {
        if (order.getDeliveryTime() != null) {
            return order.getDeliveryTime();
        }
        return order.getUpdatedAt() != null ? order.getUpdatedAt() : order.getCreatedAt();
    }

    public static Instant startOfToday() {
        return LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
    }

    public static Instant daysAgo(int days) {
        return Instant.now().minus(days, ChronoUnit.DAYS);
    }

    /** Sum over delivered orders completed at or after the given time. */
    public static double since(List<Order> orders, Instant from, ToDoubleFunction<Order> amount) {
        return round(orders.stream()
                .filter(Sales::isDelivered)
                .filter(order -> completedAt(order) != null && !completedAt(order).isBefore(from))
                .mapToDouble(amount)
                .sum());
    }

    public static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
