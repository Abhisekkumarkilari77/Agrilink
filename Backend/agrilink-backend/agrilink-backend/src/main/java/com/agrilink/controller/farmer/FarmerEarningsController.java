package com.agrilink.controller.farmer;

import com.agrilink.entity.payment.Withdrawal;
import com.agrilink.response.ApiResponse;
import com.agrilink.security.Access;
import com.agrilink.service.EarningsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/farmer")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FARMER')")
public class FarmerEarningsController {

    private final EarningsService earningsService;

    public record PayoutRequest(Double amount, String bankDetails) {}

    @GetMapping("/earnings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> earnings() {
        return ResponseEntity.ok(ApiResponse.success("Earnings fetched successfully",
                earningsService.farmer(Access.currentId())));
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<ApiResponse<Withdrawal>> withdraw(@RequestBody PayoutRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Withdrawal request sent to the admins",
                earningsService.requestFarmerPayout(Access.currentId(),
                        request.amount() == null ? 0 : request.amount(), request.bankDetails())));
    }
}
