package com.agrilink;

import com.agrilink.config.DataInitializer;
import com.agrilink.config.JwtTokenProvider;
import com.agrilink.entity.auth.OTPVerification;
import com.agrilink.entity.auth.User;
import com.agrilink.entity.customer.Address;
import com.agrilink.entity.delivery.DeliveryOTP;
import com.agrilink.entity.order.Order;
import com.agrilink.entity.payment.Payment;
import com.agrilink.entity.product.Product;
import com.agrilink.enums.AccountStatus;
import com.agrilink.enums.OrderStatus;
import com.agrilink.enums.RoleType;
import com.agrilink.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Runs the real application with mocked repositories, so no MongoDB is needed. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.data.mongodb.auto-index-creation=false",
        "spring.data.mongodb.uri=mongodb://127.0.0.1:1/agrilink?serverSelectionTimeoutMS=300",
        "spring.mongodb.uri=mongodb://127.0.0.1:1/agrilink?serverSelectionTimeoutMS=300",
        "spring.mail.host=127.0.0.1", "spring.mail.port=1",
        "logging.level.root=ERROR", "logging.level.com.agrilink=ERROR"})
@MockitoBean(types = {ActivityLogRepository.class, AddressRepository.class, CartRepository.class, CategoryRepository.class,
        ComplaintRepository.class, CustomerRepository.class, DeliveryAssignmentRepository.class, DeliveryOTPRepository.class,
        DeliveryPartnerRepository.class, DeliveryTrackingRepository.class, FarmRepository.class, FarmerRepository.class,
        InventoryRepository.class, NotificationRepository.class, OTPRepository.class, OrderRepository.class,
        PaymentRepository.class, ProductRepository.class, RefundRepository.class, ReportRepository.class,
        ReviewRepository.class, RoleRepository.class, SettingsRepository.class, TransactionRepository.class,
        UserRepository.class, VehicleRepository.class, WishlistRepository.class, WithdrawalRepository.class})
abstract class ApiTestBase {

    @MockitoBean DataInitializer seeder;
    @MockitoBean JavaMailSender mail;

    @Autowired protected UserRepository users;
    @Autowired protected OrderRepository orders;
    @Autowired protected ProductRepository products;
    @Autowired protected AddressRepository addresses;
    @Autowired protected WishlistRepository wishlists;
    @Autowired protected PaymentRepository payments;
    @Autowired protected OTPRepository otps;
    @Autowired protected DeliveryOTPRepository deliveryOtps;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected JwtTokenProvider tokens;
    @Value("${local.server.port}") int port;

    protected final HttpClient http = HttpClient.newHttpClient();
    protected String admin, farmer, delivery, customer;

    protected record Reply(int status, String body) {}

    protected User account(String name, RoleType role, AccountStatus status) {
        String email = name + "@agrilink.test";
        User user = User.builder().id("id-" + name).name(name).email(email).mobile("m-" + name)
                .password(encoder.encode("Secret@123")).role(role).status(status).build();
        when(users.findByEmail(email)).thenReturn(Optional.of(user));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    protected String tokenFor(User user) {
        return tokens.generateTokenFromUsername(user.getEmail());
    }

    @BeforeEach
    void accounts() {
        admin = tokenFor(account("admin", RoleType.ADMIN, AccountStatus.ACTIVE));
        farmer = tokenFor(account("farmer", RoleType.FARMER, AccountStatus.ACTIVE));
        delivery = tokenFor(account("delivery", RoleType.DELIVERY, AccountStatus.ACTIVE));
        customer = tokenFor(account("customer", RoleType.CUSTOMER, AccountStatus.ACTIVE));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(orders.save(any())).thenAnswer(i -> i.getArgument(0));
        when(products.save(any())).thenAnswer(i -> i.getArgument(0));
        when(payments.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    protected Reply call(String method, String path, String token, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (json != null) request.header("Content-Type", "application/json");
        request.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    protected void expect(int status, String method, String path, String token) throws Exception {
        expect(status, method, path, token, null);
    }

    protected void expect(int status, String method, String path, String token, String json) throws Exception {
        Reply reply = call(method, path, token, json);
        assertEquals(status, reply.status(), method + " " + path + " -> " + reply.body());
    }

    protected Order order(String id, String customerId, String farmerId, String partnerId, OrderStatus status) {
        Order order = Order.builder().id(id).userId(customerId).farmerId(farmerId).deliveryPartnerId(partnerId)
                .status(status).total(100).trackingSteps(new ArrayList<>()).build();
        when(orders.findById(id)).thenReturn(Optional.of(order));
        return order;
    }

    protected OTPVerification storedOtp(String target, String code) {
        OTPVerification otp = OTPVerification.builder().target(target).otp(code).expiresAt(Instant.now().plusSeconds(600)).build();
        when(otps.findTopByTargetOrderByCreatedAtDesc(target)).thenReturn(Optional.of(otp));
        return otp;
    }

    protected static String otpBody(String target, String code) {
        return "{\"target\":\"" + target + "\",\"otp\":\"" + code + "\"}";
    }
}
