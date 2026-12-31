package com.agrilink.controller.customer;

import com.agrilink.security.Access;
import com.agrilink.entity.customer.Wishlist;
import com.agrilink.entity.product.Product;
import com.agrilink.repository.ProductRepository;
import com.agrilink.repository.WishlistRepository;
import com.agrilink.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/customer/wishlist")
@RequiredArgsConstructor
public class WishlistController {

    private final WishlistRepository wishlistRepository;
    private final ProductRepository productRepository;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Product>>> getWishlistProducts() {
        String uid = Access.currentId();
        Wishlist wishlist = wishlistRepository.findByUserId(uid).orElse(Wishlist.builder().userId(uid).productIds(new ArrayList<>()).build());
        List<Product> products = productRepository.findAllById(wishlist.getProductIds());
        return ResponseEntity.ok(ApiResponse.success("Wishlist retrieved successfully", products));
    }

    @GetMapping("/ids")
    public ResponseEntity<ApiResponse<List<String>>> getWishlistProductIds() {
        String uid = Access.currentId();
        Wishlist wishlist = wishlistRepository.findByUserId(uid).orElse(Wishlist.builder().userId(uid).productIds(new ArrayList<>()).build());
        return ResponseEntity.ok(ApiResponse.success("Wishlist IDs retrieved successfully", wishlist.getProductIds()));
    }

    @PostMapping("/toggle/{productId}")
    public ResponseEntity<ApiResponse<Wishlist>> toggleWishlist(@PathVariable String productId) {
        String uid = Access.currentId();
        Wishlist wishlist = wishlistRepository.findByUserId(uid).orElseGet(() -> Wishlist.builder().userId(uid).productIds(new ArrayList<>()).build());
        if (wishlist.getProductIds().contains(productId)) {
            wishlist.getProductIds().remove(productId);
        } else {
            wishlist.getProductIds().add(productId);
        }
        Wishlist saved = wishlistRepository.save(wishlist);
        return ResponseEntity.ok(ApiResponse.success("Wishlist updated", saved));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<ApiResponse<Wishlist>> removeFromWishlist(@PathVariable String productId) {
        String uid = Access.currentId();
        Wishlist wishlist = wishlistRepository.findByUserId(uid).orElseGet(() -> Wishlist.builder().userId(uid).productIds(new ArrayList<>()).build());
        wishlist.getProductIds().remove(productId);
        Wishlist saved = wishlistRepository.save(wishlist);
        return ResponseEntity.ok(ApiResponse.success("Removed from wishlist", saved));
    }
}
