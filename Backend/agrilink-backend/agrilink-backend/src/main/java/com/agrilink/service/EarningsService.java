package com.agrilink.service;

import com.agrilink.entity.order.Order;
import com.agrilink.entity.payment.Withdrawal;
import com.agrilink.exception.BadRequestException;
import com.agrilink.repository.OrderRepository;
import com.agrilink.repository.WithdrawalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.*;
import java.util.function.ToDoubleFunction;

/** What farmers and delivery partners have earned from delivered orders, and their payout requests. */
@Service
@RequiredArgsConstructor
public class EarningsService {

    private final OrderRepository orderRepository;
    private final WithdrawalRepository withdrawalRepository;
    private final SettingsService settingsService;

    public Map<String, Object> farmer(String farmerId) {
        return summary(farmerId, orderRepository.findByFarmerId(farmerId), farmerShare());
    }

    public Map<String, Object> deliveryPartner(String partnerId) {
        return summary(partnerId, orderRepository.findByDeliveryPartnerId(partnerId), deliveryShare());
    }

    public Withdrawal requestFarmerPayout(String farmerId, double amount, String bankDetails) {
        return requestPayout(farmerId, amount, bankDetails, farmer(farmerId));
    }

    public Withdrawal requestDeliveryPayout(String partnerId, double amount, String bankDetails) {
        return requestPayout(partnerId, amount, bankDetails, deliveryPartner(partnerId));
    }

    private ToDoubleFunction<Order> farmerShare() {
        double rate = settingsService.current().getCommission();
        return order -> Sales.round(Sales.goodsValue(order) * (100 - rate) / 100);
    }

    private ToDoubleFunction<Order> deliveryShare() {
        double fee = settingsService.current().getDeliveryCharge();
        // Each order keeps the fee it was placed with; older orders fall back to today's fee
        return order -> order.getDeliveryFee() != null ? order.getDeliveryFee() : fee;
    }

    private synchronized Withdrawal requestPayout(String userId, double amount, String bankDetails,
                                                  Map<String, Object> earnings) {
        if (bankDetails == null || bankDetails.isBlank() || bankDetails.length() > 200) {
            throw new BadRequestException("Enter the bank account or UPI ID to pay.");
        }
        double available = (double) earnings.get("available");
        if (!(amount > 0) || amount > available) {
            throw new BadRequestException("You can withdraw up to Rs. " + available + ".");
        }
        return withdrawalRepository.save(Withdrawal.builder()
                .userId(userId)
                .amount(Sales.round(amount))
                .bankDetails(bankDetails.trim())
                .status("PENDING")
                .createdAt(Instant.now())
                .build());
    }

    private Map<String, Object> summary(String userId, List<Order> orders, ToDoubleFunction<Order> share) {
        List<Order> delivered = orders.stream().filter(Sales::isDelivered)
                .sorted(Comparator.comparing(Sales::completedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        double lifetime = Sales.round(delivered.stream().mapToDouble(share).sum());
        List<Withdrawal> withdrawals = withdrawalRepository.findByUserId(userId);
        double claimed = withdrawals.stream().filter(w -> !"REJECTED".equals(w.getStatus()))
                .mapToDouble(Withdrawal::getAmount).sum();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today", Sales.since(delivered, Sales.startOfToday(), share));
        data.put("weekly", Sales.since(delivered, Sales.daysAgo(7), share));
        data.put("monthly", Sales.since(delivered, Sales.daysAgo(30), share));
        data.put("lifetime", lifetime);
        data.put("available", Sales.round(Math.max(0, lifetime - claimed)));
        data.put("completedOrders", delivered.size());
        data.put("monthlyBreakdown", byMonth(delivered, share));
        data.put("transactions", delivered.stream().map(order -> Map.of(
                "id", order.getTransactionId() != null ? order.getTransactionId() : order.getId(),
                "orderId", order.getId(),
                "customer", Objects.toString(order.getCustomerName(), "Customer"),
                "amount", share.applyAsDouble(order),
                "date", day(Sales.completedAt(order)),
                "status", "EARNED")).toList());
        data.put("withdrawals", withdrawals);
        return data;
    }

    private static String day(Instant when) {
        return when == null ? "" : when.atZone(ZoneId.systemDefault()).toLocalDate().toString();
    }

    private static List<Map<String, Object>> byMonth(List<Order> delivered, ToDoubleFunction<Order> share) {
        YearMonth now = YearMonth.now();
        List<Map<String, Object>> months = new ArrayList<>();
        for (int back = 5; back >= 0; back--) {
            YearMonth month = now.minusMonths(back);
            double total = delivered.stream()
                    .filter(o -> Sales.completedAt(o) != null
                            && YearMonth.from(Sales.completedAt(o).atZone(ZoneId.systemDefault())).equals(month))
                    .mapToDouble(share).sum();
            months.add(Map.of(
                    "month", month.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    "amount", Sales.round(total)));
        }
        return months;
    }
}
