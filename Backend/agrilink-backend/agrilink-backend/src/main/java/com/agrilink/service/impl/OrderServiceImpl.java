package com.agrilink.service.impl;

import java.util.Map;
import java.util.LinkedHashMap;
import com.agrilink.service.SettingsService;
import com.agrilink.service.Pricing;
import com.agrilink.repository.ProductRepository;
import com.agrilink.entity.product.Product;
import java.util.stream.Stream;
import java.util.Set;
import java.util.EnumSet;
import com.agrilink.exception.BadRequestException;
import com.agrilink.enums.RoleType;
import com.agrilink.security.Access;
import com.agrilink.dto.order.OrderRequest;
import com.agrilink.dto.order.OrderResponse;
import com.agrilink.entity.auth.User;
import com.agrilink.entity.order.Order;
import com.agrilink.entity.order.OrderItem;
import com.agrilink.enums.OrderStatus;
import com.agrilink.exception.ResourceNotFoundException;
import com.agrilink.entity.delivery.DeliveryAssignment;
import com.agrilink.mapper.OrderMapper;
import com.agrilink.repository.DeliveryAssignmentRepository;
import com.agrilink.repository.OrderRepository;
import com.agrilink.repository.UserRepository;
import com.agrilink.response.ApiResponse;
import com.agrilink.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final DeliveryAssignmentRepository deliveryAssignmentRepository;
    private final OrderMapper orderMapper;
    private final ProductRepository productRepository;
    private final SettingsService settingsService;

    private static final Set<OrderStatus> ON_THE_WAY =
            EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.IN_TRANSIT, OrderStatus.OUT_FOR_DELIVERY);

    private static final Set<OrderStatus> FARMER_STATUSES =
            EnumSet.of(OrderStatus.FARMER_ACCEPTED, OrderStatus.PACKED, OrderStatus.CANCELLED);
    private static final Set<OrderStatus> DELIVERY_STATUSES =
            EnumSet.of(OrderStatus.IN_TRANSIT, OrderStatus.OUT_FOR_DELIVERY);

    /** An order a farmer has accepted that no delivery partner has taken yet. */
    private boolean isOpenJob(Order order) {
        return awaitingPickup(order) && order.getDeliveryPartnerId() == null;
    }

    private boolean awaitingPickup(Order order) {
        return order.getStatus() == OrderStatus.FARMER_ACCEPTED || order.getStatus() == OrderStatus.PACKED;
    }

    private void requireCanView(Order order) {
        String me = Access.currentId();
        boolean allowed = switch (Access.currentRole()) {
            case ADMIN, SUPER_ADMIN -> true;
            case CUSTOMER -> me.equals(order.getUserId());
            case FARMER -> me.equals(order.getFarmerId());
            case DELIVERY -> me.equals(order.getDeliveryPartnerId()) || isOpenJob(order);
        };
        if (!allowed) {
            throw Access.denied();
        }
    }

    private void requireCanSetStatus(Order order, OrderStatus status) {
        String me = Access.currentId();
        boolean assignedToMe = me.equals(order.getDeliveryPartnerId());
        boolean allowed = switch (Access.currentRole()) {
            case ADMIN, SUPER_ADMIN -> true;
            case CUSTOMER -> me.equals(order.getUserId()) && status == OrderStatus.CANCELLED;
            case FARMER -> me.equals(order.getFarmerId()) && FARMER_STATUSES.contains(status);
            case DELIVERY -> status == OrderStatus.REJECTED
                    ? assignedToMe || isOpenJob(order)
                    : assignedToMe && DELIVERY_STATUSES.contains(status);
        };
        if (!allowed) {
            throw Access.denied();
        }
        if (Access.currentRole() == RoleType.DELIVERY && status != OrderStatus.REJECTED
                && !Boolean.TRUE.equals(order.getOtpVerified())) {
            throw new BadRequestException("Verify the farmer's pickup OTP first.");
        }
    }

    private void returnStock(Order order) {
        if (!Boolean.TRUE.equals(order.getStockReserved())) {
            return;
        }
        for (OrderItem item : order.getItems()) {
            productRepository.findById(item.getProductId()).ifPresent(product -> {
                product.setQuantity(product.getQuantity() + item.getQuantity());
                productRepository.save(product);
            });
        }
        order.setStockReserved(false);
    }

    @Override
    public ApiResponse<OrderResponse> createOrder(String userId, OrderRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Pricing.requireCash(request.getPaymentMethod());

        Map<String, Integer> wanted = new LinkedHashMap<>();
        for (OrderItem item : request.getItems()) {
            if (item.getProductId() == null || item.getQuantity() <= 0) {
                throw new BadRequestException("Every item needs a product and a quantity of at least 1.");
            }
            wanted.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        }

        // Check the whole cart before changing anything. Names and prices come from the catalogue.
        List<Product> bought = new ArrayList<>();
        Map<String, List<OrderItem>> byFarmer = new LinkedHashMap<>();
        double goods = 0;
        for (Map.Entry<String, Integer> line : wanted.entrySet()) {
            Product product = productRepository.findById(line.getKey())
                    .filter(found -> !"HIDDEN".equals(found.getStatus()))
                    .orElseThrow(() -> new BadRequestException(
                            "A product in your cart is no longer available. Remove it and try again."));
            if (product.getQuantity() < line.getValue()) {
                throw new BadRequestException(product.getQuantity() == 0
                        ? product.getName() + " is out of stock."
                        : "Only " + product.getQuantity() + " of " + product.getName() + " left in stock.");
            }
            bought.add(product);
            goods += product.getPrice() * line.getValue();
            byFarmer.computeIfAbsent(product.getFarmerId(), id -> new ArrayList<>()).add(OrderItem.builder()
                    .productId(product.getId())
                    .name(product.getName())
                    .farmerId(product.getFarmerId())
                    .farmerName(product.getFarmerName())
                    .price(product.getPrice())
                    .quantity(line.getValue())
                    .build());
        }

        for (Product product : bought) {
            product.setQuantity(product.getQuantity() - wanted.get(product.getId()));
            product.setOrdersReceived(product.getOrdersReceived() + 1);
            productRepository.save(product);
        }

        // The customer pays one delivery charge and gets one discount, however many farms are involved.
        double charge = settingsService.current().getDeliveryCharge();
        double delivery = goods > Pricing.FREE_DELIVERY_ABOVE ? 0 : charge;
        double discount = goods > Pricing.DISCOUNT_ABOVE ? Pricing.DISCOUNT : 0;
        double grandTotal = 0;

        List<Order> placed = new ArrayList<>();
        for (Map.Entry<String, List<OrderItem>> farm : byFarmer.entrySet()) {
            double amount = farm.getValue().stream().mapToDouble(i -> i.getPrice() * i.getQuantity()).sum()
                    + (placed.isEmpty() ? delivery : 0);
            double off = Math.min(discount, amount);
            discount -= off;
            grandTotal += amount - off;

            List<String> trackingSteps = new ArrayList<>();
            trackingSteps.add("Order Placed");

            placed.add(orderRepository.save(Order.builder()
                    .userId(user.getId())
                    .customerName(user.getName())
                    .items(farm.getValue())
                    .address(request.getAddress())
                    .deliverySlot(request.getSlot())
                    .paymentMethod("COD")
                    .total(amount - off)
                    .deliveryFee(charge)
                    .stockReserved(true)
                    .status(OrderStatus.ORDER_PLACED)
                    .farmerId(farm.getKey())
                    .trackingSteps(trackingSteps)
                    .build()));
        }

        OrderResponse response = orderMapper.toResponse(placed.get(0));
        response.setGrandTotal(grandTotal);
        response.setOrderIds(placed.stream().map(Order::getId).toList());
        return ApiResponse.success("Order created successfully", response);
    }

    @Override
    public ApiResponse<OrderResponse> getOrderById(String orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        requireCanView(order);
        return ApiResponse.success("Order fetched successfully", orderMapper.toResponse(order));
    }

    @Override
    public ApiResponse<List<OrderResponse>> getCustomerOrders(String userId) {
        List<OrderResponse> orders = orderRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(orderMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Customer orders fetched successfully", orders);
    }

    @Override
    public ApiResponse<List<OrderResponse>> getFarmerOrders(String farmerId) {
        List<OrderResponse> orders = orderRepository.findByFarmerId(farmerId).stream()
                .map(orderMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Farmer orders fetched successfully", orders);
    }

    @Override
    public ApiResponse<List<OrderResponse>> getDeliveryPartnerOrders(String deliveryPartnerId) {
        List<OrderResponse> orders = orderRepository.findByDeliveryPartnerId(deliveryPartnerId).stream()
                .map(orderMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Delivery partner orders fetched successfully", orders);
    }

    @Override
    public ApiResponse<OrderResponse> updateOrderStatus(String orderId, OrderStatus status, String reason) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        requireCanSetStatus(order, status);

        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.DELIVERED) {
            throw new BadRequestException("This order is already " + order.getStatus().name().toLowerCase() + ".");
        }
        if (Access.currentRole() == RoleType.FARMER) {
            if (status == OrderStatus.FARMER_ACCEPTED && !order.getStatus().awaitsFarmer()) {
                throw new BadRequestException("This order can no longer be accepted. Refresh the page.");
            }
            if (status == OrderStatus.PACKED && order.getStatus() != OrderStatus.FARMER_ACCEPTED) {
                throw new BadRequestException("Only an accepted order can be marked as packed.");
            }
        }
        if (status == OrderStatus.CANCELLED) {
            if (!ON_THE_WAY.contains(order.getStatus())) {
                returnStock(order);
            } else if (!Access.isAdmin()) {
                throw new BadRequestException("The order has already been picked up and cannot be cancelled.");
            }
        }

        if (status == OrderStatus.REJECTED) {
            // Treatment as delivery partner rejection of assignment
            order.setDeliveryPartnerId(null);
            order.setStatus(OrderStatus.FARMER_ACCEPTED);
            order.setDeliveryAssignmentStatus("AVAILABLE");
            order.getTrackingSteps().add("Delivery Partner rejected assignment. Order returned to available pool."
                    + (reason == null || reason.isBlank() ? "" : " Reason: " + reason.trim()));
            if (Access.currentRole() == RoleType.DELIVERY) {
                List<String> declined = order.getDeclinedBy() == null ? new ArrayList<>() : new ArrayList<>(order.getDeclinedBy());
                declined.add(Access.currentId());
                order.setDeclinedBy(declined);
            }
            order = orderRepository.save(order);

            Optional<DeliveryAssignment> assignmentOpt = deliveryAssignmentRepository.findByOrderId(orderId);
            if (assignmentOpt.isPresent()) {
                DeliveryAssignment assignment = assignmentOpt.get();
                assignment.setDeliveryPartnerId(null);
                assignment.setAssignmentStatus("AVAILABLE");
                assignment.setCurrentStatus("AVAILABLE");
                deliveryAssignmentRepository.save(assignment);
            }
            return ApiResponse.success("Delivery request rejected", orderMapper.toResponse(order));
        }

        order.setStatus(status);
        order.getTrackingSteps().add("Order status updated to: " + status.name());
        if (status == OrderStatus.CANCELLED && reason != null && !reason.isBlank()) {
            order.setCancelReason(reason.length() > 300 ? reason.substring(0, 300) : reason.trim());
            order.getTrackingSteps().add("Reason: " + order.getCancelReason());
        }

        // Keep DeliveryAssignment status in sync
        Optional<DeliveryAssignment> assignmentOpt = deliveryAssignmentRepository.findByOrderId(orderId);
        if (assignmentOpt.isPresent()) {
            DeliveryAssignment assignment = assignmentOpt.get();
            assignment.setCurrentStatus(status.name());
            if (status == OrderStatus.PICKED_UP) {
                assignment.setAssignmentStatus("PICKED_UP");
                assignment.setPickedUpAt(Instant.now());
            } else if (status == OrderStatus.IN_TRANSIT) {
                assignment.setAssignmentStatus("OUT_FOR_DELIVERY");
            } else if (status == OrderStatus.OUT_FOR_DELIVERY) {
                assignment.setAssignmentStatus("OUT_FOR_DELIVERY");
            } else if (status == OrderStatus.DELIVERED) {
                assignment.setAssignmentStatus("DELIVERED");
                assignment.setDeliveredAt(Instant.now());
            }
            deliveryAssignmentRepository.save(assignment);
        }
        
        order = orderRepository.save(order);
        return ApiResponse.success("Order status updated", orderMapper.toResponse(order));
    }

    @Override
    public ApiResponse<OrderResponse> assignDeliveryPartner(String orderId, String deliveryPartnerId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        order.setDeliveryPartnerId(deliveryPartnerId);
        order.setStatus(OrderStatus.CONFIRMED);
        order.getTrackingSteps().add("Delivery Partner Assigned");

        order = orderRepository.save(order);
        return ApiResponse.success("Delivery partner assigned successfully", orderMapper.toResponse(order));
    }

    @Override
    public ApiResponse<List<OrderResponse>> getAvailableOrdersForDelivery() {
        // Retrieve current logged in partner ID from security context
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String currentPartnerId = null;
        if (auth != null && auth.getPrincipal() instanceof com.agrilink.security.CustomUserDetails) {
            currentPartnerId = ((com.agrilink.security.CustomUserDetails) auth.getPrincipal()).getId();
        }
        final String finalPartnerId = currentPartnerId;

        // Fetch orders that are pending and have no delivery partner assigned OR are explicitly assigned to this partner but not yet accepted
        List<OrderResponse> orders = Stream.of(OrderStatus.FARMER_ACCEPTED, OrderStatus.PACKED)
                .flatMap(status -> orderRepository.findByStatus(status).stream())
                .filter(order -> order.getDeliveryPartnerId() == null || order.getDeliveryPartnerId().equals(finalPartnerId))
                .filter(order -> order.getDeclinedBy() == null || !order.getDeclinedBy().contains(finalPartnerId))
                .map(orderMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Available orders fetched successfully", orders);
    }

    @Override
    public ApiResponse<OrderResponse> updateOrderTracking(String orderId, String trackingStep, OrderStatus status) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (status != null) {
            order.setStatus(status);
        }
        order.getTrackingSteps().add(trackingStep);

        order = orderRepository.save(order);
        return ApiResponse.success("Order tracking updated", orderMapper.toResponse(order));
    }
}
