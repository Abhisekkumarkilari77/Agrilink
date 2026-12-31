package com.agrilink.controller.customer;

import com.agrilink.entity.auth.User;
import com.agrilink.entity.product.Product;
import com.agrilink.entity.product.ProductReview;
import com.agrilink.enums.RoleType;
import com.agrilink.repository.ReviewRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.agrilink.entity.farmer.Farm;
import com.agrilink.repository.FarmRepository;
import com.agrilink.repository.ProductRepository;
import com.agrilink.repository.UserRepository;
import com.agrilink.response.ApiResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/customer/farmers")
@RequiredArgsConstructor
public class CustomerFarmerController {

    private final UserRepository userRepository;
    private final FarmRepository farmRepository;
    private final ProductRepository productRepository;
    private final ReviewRepository reviewRepository;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NearbyFarmerDTO {
        private String farmerId;
        private String name;
        private String farmName;
        private String farmType;
        private String description;
        private String village;
        private String district;
        private String state;
        private String pincode;
        private String lat;
        private String lng;
        private double rating;
        private int reviews;
        private long availableProducts;
        private boolean organicStatus;
        private String contact;
    }

    /** Registered farmers only. The browser works out distances from the visitor's own location. */
    @GetMapping("/nearby")
    public ResponseEntity<ApiResponse<List<NearbyFarmerDTO>>> getNearbyFarmers() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        // Phone numbers are only shown to people who are signed in.
        boolean signedIn = auth != null && auth.getPrincipal() instanceof com.agrilink.security.CustomUserDetails;

        List<NearbyFarmerDTO> result = userRepository.findByRole(RoleType.FARMER).stream()
                .filter(farmer -> farmer.getStatus() == null || !farmer.getStatus().isBlocked())
                .map(farmer -> describe(farmer, signedIn))
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Nearby farmers fetched successfully", result));
    }

    private NearbyFarmerDTO describe(User farmer, boolean signedIn) {
        Farm farm = farmRepository.findByFarmerId(farmer.getId()).orElseGet(Farm::new);
        List<Product> products = productRepository.findByFarmerId(farmer.getId()).stream()
                .filter(product -> !"HIDDEN".equals(product.getStatus()))
                .toList();
        List<ProductReview> reviews = products.stream()
                .flatMap(product -> reviewRepository.findByProductId(product.getId()).stream())
                .toList();
        String phone = farm.getContact() != null ? farm.getContact() : farmer.getMobile();

        return NearbyFarmerDTO.builder()
                .farmerId(farmer.getId())
                .name(farmer.getName())
                .farmName(farm.getFarmName() != null ? farm.getFarmName() : farmer.getFarmName())
                .farmType(farm.getFarmType())
                .description(farm.getDescription())
                .village(farm.getVillage())
                .district(farm.getDistrict())
                .state(farm.getState())
                .pincode(farm.getPincode())
                .lat(farm.getLat())
                .lng(farm.getLng())
                .rating(Math.round(reviews.stream().mapToDouble(ProductReview::getRating).average().orElse(0) * 10) / 10.0)
                .reviews(reviews.size())
                .availableProducts(products.stream().filter(product -> product.getQuantity() > 0).count())
                .organicStatus(products.stream().anyMatch(Product::isOrganic))
                .contact(signedIn ? phone : null)
                .build();
    }
}
