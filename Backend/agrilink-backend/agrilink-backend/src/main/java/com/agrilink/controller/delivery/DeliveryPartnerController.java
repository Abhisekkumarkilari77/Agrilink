package com.agrilink.controller.delivery;

import com.agrilink.entity.delivery.DeliveryPartner;
import com.agrilink.entity.payment.Withdrawal;
import com.agrilink.enums.AccountStatus;
import com.agrilink.repository.DeliveryPartnerRepository;
import com.agrilink.response.ApiResponse;
import com.agrilink.security.Access;
import com.agrilink.service.EarningsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** The signed-in delivery partner's availability, earnings and payouts. */
@RestController
@RequestMapping("/delivery")
@RequiredArgsConstructor
@PreAuthorize("hasRole('DELIVERY')")
public class DeliveryPartnerController {

    private final DeliveryPartnerRepository deliveryPartnerRepository;
    private final EarningsService earningsService;

    public record Availability(Boolean online) {}

    public record PayoutRequest(Double amount, String bankDetails) {}

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> status() {
        boolean online = deliveryPartnerRepository.findByUserId(Access.currentId())
                .map(DeliveryPartner::isOnline).orElse(false);
        return ResponseEntity.ok(ApiResponse.success("Status fetched successfully", Map.of("online", online)));
    }

    @PutMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> setStatus(@RequestBody Availability request) {
        String me = Access.currentId();
        DeliveryPartner partner = deliveryPartnerRepository.findByUserId(me)
                .orElseGet(() -> DeliveryPartner.builder().userId(me).status(AccountStatus.ACTIVE).build());
        partner.setOnline(Boolean.TRUE.equals(request.online()));
        deliveryPartnerRepository.save(partner);
        return ResponseEntity.ok(ApiResponse.success(partner.isOnline() ? "You are online" : "You are offline",
                Map.of("online", partner.isOnline())));
    }

    @GetMapping("/earnings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> earnings() {
        return ResponseEntity.ok(ApiResponse.success("Earnings fetched successfully",
                earningsService.deliveryPartner(Access.currentId())));
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<ApiResponse<Withdrawal>> withdraw(@RequestBody PayoutRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Withdrawal request sent to the admins",
                earningsService.requestDeliveryPayout(Access.currentId(),
                        request.amount() == null ? 0 : request.amount(), request.bankDetails())));
    }
}
