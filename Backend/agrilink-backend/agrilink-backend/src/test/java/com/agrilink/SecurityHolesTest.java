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

/** Access-control and authentication checks. Runs the real application with mocked repositories, so no MongoDB is needed. */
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
        UserRepository.class, VehicleRepository.class, WishlistRepository.class})
class SecurityHolesTest {

    @MockitoBean DataInitializer seeder;
    @MockitoBean JavaMailSender mail;

    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    @Autowired ProductRepository products;
    @Autowired AddressRepository addresses;
    @Autowired WishlistRepository wishlists;
    @Autowired PaymentRepository payments;
    @Autowired OTPRepository otps;
    @Autowired DeliveryOTPRepository deliveryOtps;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtTokenProvider tokens;
    @Value("${local.server.port}") int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private String admin, farmer, delivery, customer;

    record Reply(int status, String body) {}

    private User account(String name, RoleType role, AccountStatus status) {
        String email = name + "@agrilink.test";
        User user = User.builder().id("id-" + name).name(name).email(email).mobile("m-" + name)
                .password(encoder.encode("Secret@123")).role(role).status(status).build();
        when(users.findByEmail(email)).thenReturn(Optional.of(user));
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    private String tokenFor(User user) {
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

    private Reply call(String method, String path, String token, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (json != null) request.header("Content-Type", "application/json");
        request.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    private void expect(int status, String method, String path, String token) throws Exception {
        expect(status, method, path, token, null);
    }

    private void expect(int status, String method, String path, String token, String json) throws Exception {
        Reply reply = call(method, path, token, json);
        assertEquals(status, reply.status(), method + " " + path + " -> " + reply.body());
    }

    private Order order(String id, String customerId, String farmerId, String partnerId, OrderStatus status) {
        Order order = Order.builder().id(id).userId(customerId).farmerId(farmerId).deliveryPartnerId(partnerId)
                .status(status).total(100).trackingSteps(new ArrayList<>()).build();
        when(orders.findById(id)).thenReturn(Optional.of(order));
        return order;
    }

    private OTPVerification storedOtp(String target, String code) {
        OTPVerification otp = OTPVerification.builder().target(target).otp(code).expiresAt(Instant.now().plusSeconds(600)).build();
        when(otps.findTopByTargetOrderByCreatedAtDesc(target)).thenReturn(Optional.of(otp));
        return otp;
    }

    private static String otpBody(String target, String code) {
        return "{\"target\":\"" + target + "\",\"otp\":\"" + code + "\"}";
    }

    // ---- OTP ----

    @Test
    void universalOtpDoesNotLogAnyoneIn() throws Exception {
        Reply reply = call("POST", "/auth/verify-otp", null, otpBody("admin@agrilink.test", "123456"));
        assertEquals(400, reply.status(), reply.body());
        assertFalse(reply.body().contains("token"));
    }

    @Test
    void universalOtpDoesNotResetPasswords() throws Exception {
        expect(400, "POST", "/auth/reset-password?otp=123456&newPassword=Changed@123&email=admin@agrilink.test", null);
        verify(users, never()).save(any());
    }

    @Test
    void passwordResetNeedsTheEmailTheCodeWasSentTo() throws Exception {
        expect(400, "POST", "/auth/reset-password?otp=654321&newPassword=Changed@123", null);
        verify(users, never()).save(any());
    }

    @Test
    void realOtpWorksOnceAndKeepsAnAdminActive() throws Exception {
        storedOtp("admin@agrilink.test", "654321");
        expect(200, "POST", "/auth/verify-otp", null, otpBody("admin@agrilink.test", "654321"));
        verify(otps).deleteByTarget("admin@agrilink.test");
        assertEquals(AccountStatus.ACTIVE, users.findById("id-admin").orElseThrow().getStatus());
    }

    @Test
    void otpIsThrownAwayAfterFiveWrongGuesses() throws Exception {
        storedOtp("customer@agrilink.test", "654321");
        for (int i = 0; i < 4; i++) {
            expect(400, "POST", "/auth/verify-otp", null, otpBody("customer@agrilink.test", "000000"));
        }
        verify(otps, never()).deleteByTarget("customer@agrilink.test");
        expect(400, "POST", "/auth/verify-otp", null, otpBody("customer@agrilink.test", "000000"));
        verify(otps).deleteByTarget("customer@agrilink.test");
    }

    @Test
    void otpCannotReactivateASuspendedAccount() throws Exception {
        User blocked = account("blocked", RoleType.CUSTOMER, AccountStatus.SUSPENDED);
        storedOtp(blocked.getEmail(), "654321");
        expect(400, "POST", "/auth/verify-otp", null, otpBody(blocked.getEmail(), "654321"));
        assertEquals(AccountStatus.SUSPENDED, blocked.getStatus());
    }

    @Test
    void registeringCannotReplaceAVerifiedAccountAwaitingApproval() throws Exception {
        User waiting = account("waiting", RoleType.FARMER, AccountStatus.PENDING);
        storedOtp(waiting.getEmail(), "654321");
        expect(200, "POST", "/auth/verify-otp", null, otpBody(waiting.getEmail(), "654321"));
        expect(400, "POST", "/auth/register/customer", null,
                "{\"name\":\"Intruder\",\"email\":\"" + waiting.getEmail() + "\",\"mobile\":\"9123456780\",\"password\":\"Secret@123\"}");
        verify(users, never()).delete(any());
    }

    // ---- tokens and blocked accounts ----

    @Test
    void madeUpMockTokenIsRejected() throws Exception {
        Optional<User> demo = users.findByEmail("customer@agrilink.test");
        when(users.findByEmail("customer@agrilink.com")).thenReturn(demo);
        expect(401, "GET", "/auth/profile", "mock-jwt-token-for-anyone-1");
    }

    @Test
    void rejectedAndSuspendedAccountsCannotLogInOrUseOldTokens() throws Exception {
        for (AccountStatus status : List.of(AccountStatus.REJECTED, AccountStatus.SUSPENDED)) {
            User blocked = account("x-" + status, RoleType.FARMER, status);
            expect(400, "POST", "/auth/login", null,
                    "{\"username\":\"" + blocked.getEmail() + "\",\"password\":\"Secret@123\"}");
            expect(401, "GET", "/auth/profile", tokenFor(blocked));
        }
    }

    @Test
    void secretsAreNotWrittenInTheConfigFile() throws Exception {
        String config = new ClassPathResource("application.properties").getContentAsString(StandardCharsets.UTF_8);
        for (String key : List.of("app.jwt.secret", "spring.mail.username", "spring.mail.password")) {
            String line = config.lines().filter(l -> l.startsWith(key + "=")).findFirst().orElse(key + "=");
            assertTrue(line.substring(key.length() + 1).startsWith("${"), key + " must come from the environment");
        }
    }

    @Test
    void onlyASuperAdminCanBlockAnAdminAccount() throws Exception {
        String superAdmin = tokenFor(account("root", RoleType.SUPER_ADMIN, AccountStatus.ACTIVE));
        expect(403, "PUT", "/admin/users/id-root/reject", admin);
        expect(403, "PUT", "/admin/users/id-admin/reject", admin);
        expect(200, "PUT", "/admin/users/id-admin/reject", superAdmin);
    }

    // ---- data leaks ----

    @Test
    void responsesNeverContainPasswordHashOrAadhaar() throws Exception {
        User user = users.findById("id-farmer").orElseThrow();
        user.setAadhaarNumber("999988887777");
        when(users.findByRoleAndStatus(RoleType.FARMER, AccountStatus.PENDING)).thenReturn(List.of(user));
        for (Reply reply : List.of(call("GET", "/auth/profile", farmer, null), call("GET", "/admin/pending-farmers", admin, null))) {
            assertEquals(200, reply.status(), reply.body());
            assertFalse(reply.body().contains("$2a$"), "password hash leaked");
            assertFalse(reply.body().contains("999988887777"), "aadhaar leaked");
        }
    }

    // ---- email ----

    @Test
    void onlyAdminsCanSendMail() throws Exception {
        String message = "{\"to\":\"a@agrilink.test\",\"subject\":\"s\",\"body\":\"b\"}";
        expect(401, "POST", "/email/send", null, message);
        expect(403, "POST", "/email/send", customer, message);
        expect(200, "POST", "/email/send", admin, message);
    }

    // ---- addresses and wishlist ----

    @Test
    void addressesAndWishlistNeedALogin() throws Exception {
        expect(401, "GET", "/customer/addresses?userId=id-customer", null);
        expect(401, "GET", "/customer/wishlist?userId=id-customer", null);
        expect(200, "GET", "/customer/farmers/nearby", null);
    }

    @Test
    void userIdParameterCannotReachSomeoneElsesData() throws Exception {
        expect(200, "GET", "/customer/addresses?userId=id-other", customer);
        expect(200, "GET", "/customer/wishlist?userId=id-other", customer);
        verify(addresses, never()).findByUserId("id-other");
        verify(wishlists, never()).findByUserId("id-other");
        expect(403, "GET", "/customer/addresses/id-other", customer);
    }

    @Test
    void someoneElsesAddressCannotBeChangedOrDeleted() throws Exception {
        Address address = new Address();
        address.setId("a1");
        address.setUserId("id-other");
        when(addresses.findById("a1")).thenReturn(Optional.of(address));
        expect(403, "PUT", "/customer/addresses/a1", customer, "{\"isDefault\":false}");
        expect(403, "DELETE", "/customer/addresses/a1", customer);
        verify(addresses, never()).save(any());
        verify(addresses, never()).deleteById(any());
    }

    // ---- orders ----

    @Test
    void customersOnlySeeAndCancelTheirOwnOrders() throws Exception {
        order("theirs", "id-other", "id-otherfarmer", null, OrderStatus.ORDER_PLACED);
        order("mine", "id-customer", "id-farmer", null, OrderStatus.ORDER_PLACED);
        expect(403, "GET", "/orders/theirs", customer);
        expect(403, "PUT", "/orders/theirs/status?status=CANCELLED", customer);
        expect(403, "GET", "/orders/customer/id-other", customer);
        expect(403, "POST", "/orders/customer/id-other", customer,
                "{\"items\":[{\"quantity\":1,\"price\":1}],\"address\":\"a\",\"slot\":\"s\",\"paymentMethod\":\"COD\",\"total\":1}");
        expect(403, "PUT", "/orders/mine/status?status=DELIVERED", customer);
        expect(200, "GET", "/orders/mine", customer);
        expect(200, "GET", "/orders/customer/id-customer", customer);
        expect(200, "PUT", "/orders/mine/status?status=CANCELLED", customer);
    }

    @Test
    void farmersOnlyHandleTheirOwnOrders() throws Exception {
        order("theirs", "id-other", "id-otherfarmer", null, OrderStatus.ORDER_PLACED);
        order("mine", "id-other", "id-farmer", null, OrderStatus.ORDER_PLACED);
        expect(403, "PUT", "/farmer/orders/theirs/accept", farmer);
        expect(403, "PUT", "/orders/theirs/status?status=CANCELLED", farmer);
        expect(403, "GET", "/orders/farmer/id-otherfarmer", farmer);
        expect(403, "PUT", "/orders/mine/status?status=DELIVERED", farmer);
        expect(200, "GET", "/orders/farmer/id-farmer", farmer);
        expect(200, "PUT", "/farmer/orders/mine/accept", farmer);
        expect(200, "PUT", "/orders/mine/status?status=PACKED", farmer);
    }

    @Test
    void adminsCanStillChangeAnyOrder() throws Exception {
        order("any", "id-other", "id-otherfarmer", null, OrderStatus.ORDER_PLACED);
        expect(200, "GET", "/orders/any", admin);
        expect(200, "PUT", "/orders/any/status?status=CANCELLED", admin);
    }

    // ---- delivery ----

    @Test
    void deliveryPartnersCannotTouchAnotherPartnersOrder() throws Exception {
        order("theirs", "id-other", "id-farmer", "id-otherpartner", OrderStatus.DELIVERY_ACCEPTED);
        expect(403, "POST", "/delivery/orders/theirs/accept", delivery);
        expect(403, "POST", "/delivery/orders/theirs/pickup/generate", delivery);
        expect(403, "POST", "/delivery/orders/theirs/pickup?otp=654321", delivery);
        expect(403, "POST", "/delivery/orders/theirs/complete?paymentMethod=COD", delivery);
        expect(403, "PUT", "/orders/theirs/status?status=IN_TRANSIT", delivery);
        expect(403, "GET", "/delivery/orders/id-otherpartner", delivery);
        expect(403, "POST", "/delivery/id-otherpartner/accept/theirs", delivery);
    }

    @Test
    void pickupCannotBeSkipped() throws Exception {
        order("mine", "id-other", "id-farmer", "id-delivery", OrderStatus.DELIVERY_ACCEPTED);
        expect(400, "POST", "/delivery/orders/mine/pickup?otp=123456", delivery);
        expect(403, "PUT", "/orders/mine/status?status=PICKED_UP", delivery);
        expect(400, "PUT", "/orders/mine/status?status=IN_TRANSIT", delivery);
        expect(400, "POST", "/delivery/orders/mine/complete?paymentMethod=COD", delivery);
        verify(orders, never()).save(any());
    }

    @Test
    void theNormalDeliveryFlowStillWorks() throws Exception {
        order("job", "id-other", "id-farmer", null, OrderStatus.FARMER_ACCEPTED);
        expect(200, "POST", "/delivery/orders/job/accept", delivery);
        when(deliveryOtps.findTopByOrderIdOrderByGeneratedAtDesc("job")).thenReturn(Optional.of(DeliveryOTP.builder()
                .orderId("job").otp("654321").status("ACTIVE").expiresAt(Instant.now().plusSeconds(600)).build()));
        expect(200, "POST", "/delivery/orders/job/pickup?otp=654321", delivery);
        expect(200, "PUT", "/orders/job/status?status=IN_TRANSIT", delivery);
        expect(200, "PUT", "/orders/job/status?status=OUT_FOR_DELIVERY", delivery);
        expect(200, "POST", "/delivery/orders/job/complete?paymentMethod=COD", delivery);
    }

    @Test
    void onlyOfferedJobsCanBeAcceptedOrRejected() throws Exception {
        order("early", "id-other", "id-farmer", null, OrderStatus.ORDER_PLACED);
        expect(400, "POST", "/delivery/orders/early/accept", delivery);
        expect(403, "PUT", "/orders/early/status?status=REJECTED", delivery);
        order("offered", "id-other", "id-farmer", null, OrderStatus.FARMER_ACCEPTED);
        expect(200, "PUT", "/orders/offered/status?status=REJECTED", delivery);
    }

    // ---- products ----

    @Test
    void farmersOnlyChangeTheirOwnProducts() throws Exception {
        Product theirs = Product.builder().id("p-theirs").farmerId("id-otherfarmer").name("Tomato").category("Vegetables").price(30).quantity(5).build();
        Product mine = Product.builder().id("p-mine").farmerId("id-farmer").name("Okra").category("Vegetables").price(30).quantity(5).build();
        for (Product p : List.of(theirs, mine)) {
            when(products.findById(p.getId())).thenReturn(Optional.of(p));
            when(products.existsById(p.getId())).thenReturn(true);
        }
        String update = "{\"name\":\"Hacked\",\"category\":\"Vegetables\",\"price\":1,\"quantity\":1}";
        expect(403, "PUT", "/products/p-theirs", farmer, update);
        expect(403, "DELETE", "/products/p-theirs", farmer);
        expect(403, "POST", "/products/farmer/id-otherfarmer", farmer, update);
        verify(products, never()).save(any());
        verify(products, never()).deleteById(any());
        expect(200, "PUT", "/products/p-mine", farmer, update);
        expect(200, "DELETE", "/products/p-mine", farmer);
    }

    // ---- payments ----

    @Test
    void paymentsArePrivateAndOnlyAdminsChangeTheirStatus() throws Exception {
        order("theirs", "id-other", "id-otherfarmer", null, OrderStatus.ORDER_PLACED);
        order("mine", "id-customer", "id-farmer", null, OrderStatus.ORDER_PLACED);
        Payment theirs = Payment.builder().id("pay-theirs").userId("id-other").orderId("theirs").amount(100).build();
        Payment mine = Payment.builder().id("pay-mine").userId("id-customer").orderId("mine").amount(100).build();
        when(payments.findById("pay-theirs")).thenReturn(Optional.of(theirs));
        when(payments.findById("pay-mine")).thenReturn(Optional.of(mine));

        expect(403, "GET", "/payments/user/id-other", customer);
        expect(403, "GET", "/payments/pay-theirs/status", customer);
        expect(403, "POST", "/payments/initiate", customer, "{\"orderId\":\"theirs\",\"amount\":100,\"method\":\"COD\"}");
        expect(403, "PUT", "/payments/pay-mine/status?status=SUCCESS", customer);
        verify(payments, never()).save(any());

        expect(200, "GET", "/payments/user/id-customer", customer);
        expect(200, "GET", "/payments/pay-mine/status", customer);
        expect(200, "POST", "/payments/initiate", customer, "{\"orderId\":\"mine\",\"amount\":100,\"method\":\"COD\"}");
        expect(200, "PUT", "/payments/pay-mine/status?status=SUCCESS", admin);
    }
}
