package com.agrilink.service.impl;

import com.agrilink.service.Sales;
import com.agrilink.exception.BadRequestException;
import com.agrilink.enums.RoleType;
import com.agrilink.repository.OrderRepository;
import com.agrilink.security.Access;
import com.agrilink.dto.product.ProductRequest;
import com.agrilink.dto.product.ProductResponse;
import com.agrilink.entity.auth.User;
import com.agrilink.entity.product.Product;
import com.agrilink.exception.ResourceNotFoundException;
import com.agrilink.mapper.ProductMapper;
import com.agrilink.entity.farmer.Farm;
import com.agrilink.repository.FarmRepository;
import com.agrilink.repository.ProductRepository;
import com.agrilink.repository.UserRepository;
import com.agrilink.response.ApiResponse;
import com.agrilink.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final FarmRepository farmRepository;
    private final ProductMapper productMapper;
    private final OrderRepository orderRepository;

    @Override
    public ApiResponse<ProductResponse> createProduct(String farmerId, ProductRequest request) {
        Access.requireOwner(farmerId);
        User farmer = userRepository.findById(farmerId)
                .orElseThrow(() -> new ResourceNotFoundException("Farmer not found"));

        Farm farm = farmRepository.findByFarmerId(farmerId).orElse(null);
        String village = farm != null && farm.getVillage() != null ? farm.getVillage() : "Nelamangala";

        Product product = Product.builder()
                .farmerId(farmerId)
                .farmerName(farmer.getName())
                .farmName(farmer.getFarmName())
                .name(request.getName())
                .category(request.getCategory())
                .price(request.getPrice())
                .quantity(request.getQuantity())
                .organic(Boolean.TRUE.equals(request.getOrganic()))
                .description(request.getDescription())
                .image(request.getImage())
                .village(village)
                .verifiedFarmer(true)
                .build();

        product = productRepository.save(product);
        return ApiResponse.success("Product created successfully", productMapper.toResponse(product));
    }

    @Override
    public ApiResponse<ProductResponse> updateProduct(String productId, ProductRequest request) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        Access.requireOwner(product.getFarmerId());

        product.setName(request.getName());
        product.setCategory(request.getCategory());
        product.setPrice(request.getPrice());
        product.setQuantity(request.getQuantity());
        product.setOrganic(Boolean.TRUE.equals(request.getOrganic()));
        product.setDescription(request.getDescription());
        
        if (request.getImage() != null) {
            product.setImage(request.getImage());
        }

        product = productRepository.save(product);
        return ApiResponse.success("Product updated successfully", productMapper.toResponse(product));
    }

    @Override
    public ApiResponse<Void> deleteProduct(String productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        Access.requireOwner(product.getFarmerId());
        if (Access.currentRole() == RoleType.FARMER && hasOpenOrder(product)) {
            throw new BadRequestException("This product is part of an order that is still open. Finish or reject that order first.");
        }

        productRepository.deleteById(productId);
        return ApiResponse.success("Product deleted successfully", null);
    }

    @Override
    public ApiResponse<ProductResponse> getProductById(String productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return ApiResponse.success("Product fetched successfully", productMapper.toResponse(product));
    }

    @Override
    public ApiResponse<List<ProductResponse>> getAllProducts() {
        List<ProductResponse> products = productRepository.findAll().stream()
                .filter(product -> !"HIDDEN".equals(product.getStatus()))
                .map(productMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Products fetched successfully", products);
    }

    @Override
    public ApiResponse<List<ProductResponse>> getProductsByFarmer(String farmerId) {
        List<ProductResponse> products = productRepository.findByFarmerId(farmerId).stream()
                .map(productMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Farmer products fetched successfully", products);
    }

    @Override
    public ApiResponse<List<ProductResponse>> searchProducts(String query) {
        List<ProductResponse> products = productRepository.searchProducts(query).stream()
                .filter(product -> !"HIDDEN".equals(product.getStatus()))
                .map(productMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Search results fetched successfully", products);
    }

    @Override
    public ApiResponse<List<ProductResponse>> getProductsByCategory(String category) {
        List<ProductResponse> products = productRepository.findByCategory(category).stream()
                .filter(product -> !"HIDDEN".equals(product.getStatus()))
                .map(productMapper::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Category products fetched successfully", products);
    }

    private boolean hasOpenOrder(Product product) {
        return orderRepository.findByFarmerId(product.getFarmerId()).stream()
                .filter(order -> !Sales.isDelivered(order) && !Sales.isCancelled(order))
                .anyMatch(order -> order.getItems() != null && order.getItems().stream()
                        .anyMatch(item -> product.getId().equals(item.getProductId())));
    }
}
