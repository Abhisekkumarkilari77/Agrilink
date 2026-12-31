package com.agrilink.controller.admin;

import com.agrilink.repository.UserRepository;
import com.agrilink.repository.WithdrawalRepository;
import com.agrilink.entity.payment.Withdrawal;
import java.util.Comparator;
import java.time.Instant;
import com.agrilink.exception.BadRequestException;
import com.agrilink.exception.ResourceNotFoundException;
import com.agrilink.entity.admin.Settings;
import com.agrilink.entity.payment.Refund;
import com.agrilink.entity.complaint.Complaint;
import com.agrilink.entity.product.Product;
import com.agrilink.entity.order.Order;
import com.agrilink.dto.product.ProductResponse;
import com.agrilink.dto.order.OrderResponse;
import com.agrilink.mapper.ProductMapper;
import com.agrilink.mapper.OrderMapper;
import com.agrilink.repository.RefundRepository;
import com.agrilink.repository.ComplaintRepository;
import com.agrilink.repository.ProductRepository;
import com.agrilink.repository.OrderRepository;
import com.agrilink.service.Sales;
import com.agrilink.service.SettingsService;
import com.agrilink.service.impl.AdminInsightsService;
import com.agrilink.entity.auth.User;
import com.agrilink.response.ApiResponse;
import com.agrilink.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final AdminInsightsService insightsService;
    private final SettingsService settingsService;
    private final OrderRepository orderRepository;
    private final OrderMapper orderMapper;
    private final ProductRepository productRepository;
    private final ProductMapper productMapper;
    private final ComplaintRepository complaintRepository;
    private final RefundRepository refundRepository;
    private final WithdrawalRepository withdrawalRepository;
    private final UserRepository userRepository;

    @GetMapping("/withdrawals")
    public ResponseEntity<ApiResponse<List<java.util.Map<String, Object>>>> getWithdrawals() {
        List<java.util.Map<String, Object>> requests = withdrawalRepository.findAll().stream()
                .sorted(Comparator.comparing(Withdrawal::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(w -> {
                    User user = userRepository.findById(w.getUserId()).orElse(null);
                    java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                    row.put("id", w.getId());
                    row.put("name", user != null ? user.getName() : "Removed user");
                    row.put("role", user != null ? user.getRole() : null);
                    row.put("amount", w.getAmount());
                    row.put("bankDetails", w.getBankDetails());
                    row.put("status", w.getStatus());
                    row.put("createdAt", w.getCreatedAt());
                    return row;
                })
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Withdrawal requests fetched successfully", requests));
    }

    /** "pay" once the money has been sent by hand, or "reject" to return it to the user's balance. */
    @PutMapping("/withdrawals/{withdrawalId}/{action:pay|reject}")
    public ResponseEntity<ApiResponse<Withdrawal>> closeWithdrawal(@PathVariable String withdrawalId,
                                                                   @PathVariable String action) {
        Withdrawal withdrawal = withdrawalRepository.findById(withdrawalId)
                .orElseThrow(() -> new ResourceNotFoundException("Withdrawal request not found"));
        if (!"PENDING".equals(withdrawal.getStatus())) {
            throw new BadRequestException("This request is already closed.");
        }
        withdrawal.setStatus("pay".equals(action) ? "PAID" : "REJECTED");
        return ResponseEntity.ok(ApiResponse.success("Request updated", withdrawalRepository.save(withdrawal)));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<User>>> getUsers() {
        return ResponseEntity.ok(adminService.getAllUsers());
    }

    @PutMapping("/users/{userId}/suspend")
    public ResponseEntity<ApiResponse<User>> suspendUser(@PathVariable String userId) {
        return ResponseEntity.ok(adminService.suspendUser(userId));
    }

    @DeleteMapping("/users/{userId}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(@PathVariable String userId) {
        return ResponseEntity.ok(adminService.deleteUser(userId));
    }

    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<List<OrderResponse>>> getOrders() {
        List<OrderResponse> orders = orderRepository.findAll().stream()
                .sorted(Comparator.comparing(Order::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(orderMapper::toResponse)
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Orders fetched successfully", orders));
    }

    @PostMapping("/orders/{orderId}/refund")
    public ResponseEntity<ApiResponse<Void>> refundOrder(@PathVariable String orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (!Sales.isCancelled(order)) {
            throw new BadRequestException("Only a cancelled order can be refunded.");
        }
        if ("REFUNDED".equals(order.getPaymentStatus())) {
            throw new BadRequestException("This order was already refunded.");
        }
        boolean collected = "PAID".equals(order.getPaymentStatus()) || "SUCCESS".equals(order.getPaymentStatus())
                || Boolean.TRUE.equals(order.getPaymentCollected());
        if (!collected) {
            throw new BadRequestException("No money was collected for this order, so there is nothing to refund.");
        }
        refundRepository.save(Refund.builder().orderId(orderId).amount(order.getTotal())
                .reason("Order cancelled").status("RECORDED").createdAt(Instant.now()).build());
        order.setPaymentStatus("REFUNDED");
        orderRepository.save(order);
        return ResponseEntity.ok(ApiResponse.success(
                "Refund recorded. No payment gateway is connected, so send the money to the customer yourself.", null));
    }

    @GetMapping("/products")
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getProducts() {
        return ResponseEntity.ok(ApiResponse.success("Products fetched successfully",
                productRepository.findAll().stream().map(productMapper::toResponse).toList()));
    }

    @PutMapping("/products/{productId}/visibility")
    public ResponseEntity<ApiResponse<ProductResponse>> setVisibility(@PathVariable String productId,
                                                                      @RequestParam boolean hidden) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        product.setStatus(hidden ? "HIDDEN" : "AVAILABLE");
        return ResponseEntity.ok(ApiResponse.success(hidden ? "Product hidden" : "Product visible",
                productMapper.toResponse(productRepository.save(product))));
    }

    @GetMapping("/complaints")
    public ResponseEntity<ApiResponse<List<Complaint>>> getComplaints() {
        List<Complaint> complaints = complaintRepository.findAll().stream()
                .sorted(Comparator.comparing(Complaint::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Complaints fetched successfully", complaints));
    }

    @PutMapping("/complaints/{complaintId}/resolve")
    public ResponseEntity<ApiResponse<Complaint>> resolveComplaint(@PathVariable String complaintId) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));
        complaint.setStatus("RESOLVED");
        return ResponseEntity.ok(ApiResponse.success("Complaint resolved", complaintRepository.save(complaint)));
    }

    @GetMapping("/analytics")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> getAnalytics() {
        return ResponseEntity.ok(ApiResponse.success("Analytics fetched successfully", insightsService.analytics()));
    }

    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<Settings>> getSettings() {
        return ResponseEntity.ok(ApiResponse.success("Settings fetched successfully", settingsService.current()));
    }

    @PutMapping("/settings")
    public ResponseEntity<ApiResponse<Settings>> saveSettings(@RequestBody Settings settings) {
        return ResponseEntity.ok(ApiResponse.success("Settings saved", settingsService.save(settings)));
    }

    @GetMapping("/pending-farmers")
    public ResponseEntity<ApiResponse<List<User>>> getPendingFarmers() {
        return ResponseEntity.ok(adminService.getPendingFarmers());
    }

    @GetMapping("/pending-delivery-partners")
    public ResponseEntity<ApiResponse<List<User>>> getPendingDeliveryPartners() {
        return ResponseEntity.ok(adminService.getPendingDeliveryPartners());
    }

    @PutMapping("/users/{userId}/approve")
    public ResponseEntity<ApiResponse<User>> approveUser(@PathVariable String userId) {
        return ResponseEntity.ok(adminService.approveUser(userId));
    }

    @PutMapping("/users/{userId}/reject")
    public ResponseEntity<ApiResponse<User>> rejectUser(@PathVariable String userId, @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(adminService.rejectUser(userId, reason));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> getDashboardData() {
        return ResponseEntity.ok(adminService.getDashboardData());
    }
}
