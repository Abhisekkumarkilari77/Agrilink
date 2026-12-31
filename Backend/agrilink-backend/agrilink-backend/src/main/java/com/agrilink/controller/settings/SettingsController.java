package com.agrilink.controller.settings;

import com.agrilink.service.Pricing;
import com.agrilink.entity.admin.Settings;
import com.agrilink.response.ApiResponse;
import com.agrilink.service.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final SettingsService settingsService;

    /** The values the shop needs to show prices. */
    @GetMapping("/public")
    public ResponseEntity<ApiResponse<Map<String, Double>>> publicSettings() {
        Settings settings = settingsService.current();
        return ResponseEntity.ok(ApiResponse.success("Settings fetched successfully", Map.of(
                "deliveryCharge", settings.getDeliveryCharge(),
                "freeDeliveryAbove", Pricing.FREE_DELIVERY_ABOVE,
                "discount", Pricing.DISCOUNT,
                "discountAbove", Pricing.DISCOUNT_ABOVE,
                "gst", settings.getGst(),
                "maxRadius", settings.getMaxRadius())));
    }
}
