package com.agrilink.controller.product;

import com.agrilink.response.ApiResponse;
import com.agrilink.entity.auth.User;
import com.agrilink.entity.product.Product;
import com.agrilink.entity.product.ProductReview;
import com.agrilink.enums.OrderStatus;
import com.agrilink.exception.BadRequestException;
import com.agrilink.exception.ResourceNotFoundException;
import com.agrilink.repository.OrderRepository;
import com.agrilink.repository.ProductRepository;
import com.agrilink.repository.ReviewRepository;
import com.agrilink.repository.UserRepository;
import com.agrilink.security.Access;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/products/{productId}/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    @Data
    public static class ReviewRequest {
        @Min(1)
        @Max(5)
        private Integer rating;

        @NotBlank(message = "Write a few words about the product")
        @Size(max = 500)
        private String comment;
    }

    /** Only someone who received the product may review it, once; writing again replaces it. */
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<ProductReview>> review(@PathVariable String productId,
                                                             @Valid @RequestBody ReviewRequest request) {
        if (request.getRating() == null) {
            throw new BadRequestException("Choose a rating from 1 to 5.");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        String me = Access.currentId();
        boolean received = orderRepository.findByUserId(me).stream()
                .filter(order -> order.getStatus() == OrderStatus.DELIVERED)
                .flatMap(order -> order.getItems().stream())
                .anyMatch(item -> productId.equals(item.getProductId()));
        if (!received) {
            throw new BadRequestException("You can review a product after it has been delivered to you.");
        }

        ProductReview review = reviewRepository.findByProductId(productId).stream()
                .filter(existing -> me.equals(existing.getUserId()))
                .findFirst()
                .orElseGet(() -> ProductReview.builder().productId(productId).userId(me).build());
        review.setUserName(userRepository.findById(me).map(User::getName).orElse("Customer"));
        review.setRating(request.getRating());
        review.setComment(request.getComment().trim());
        reviewRepository.save(review);

        List<ProductReview> all = reviewRepository.findByProductId(productId);
        product.setReviewCount(all.size());
        product.setRating(Math.round(all.stream().mapToDouble(ProductReview::getRating).average().orElse(0) * 10) / 10.0);
        productRepository.save(product);
        return ResponseEntity.ok(ApiResponse.success("Review saved", review));
    }
}
