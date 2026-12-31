package com.agrilink;

import com.agrilink.entity.customer.Address;
import com.agrilink.entity.auth.User;
import com.agrilink.entity.order.Order;
import com.agrilink.entity.order.OrderItem;
import com.agrilink.entity.product.Product;
import com.agrilink.entity.product.ProductReview;
import com.agrilink.enums.OrderStatus;
import com.agrilink.enums.RoleType;
import com.agrilink.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomerFeaturesTest extends ApiTestBase {

    @Autowired private ReviewRepository reviews;
    @Autowired private AddressRepository addresses;

    private Product tomato;
    private Product mango;

    @BeforeEach
    void catalogue() {
        tomato = product("p1", "id-farmer", "Tomato", 100, 10);
        mango = product("p2", "id-farmer2", "Mango", 80, 5);
        when(products.save(any())).thenAnswer(i -> i.getArgument(0));
        when(orders.save(any())).thenAnswer(i -> {
            Order order = i.getArgument(0);
            if (order.getId() == null) order.setId("order-" + order.getFarmerId());
            return order;
        });
    }

    private Product product(String id, String farmerId, String name, double price, int quantity) {
        Product product = Product.builder().id(id).farmerId(farmerId).farmerName("F " + name).name(name)
                .category("Vegetables").price(price).quantity(quantity).build();
        when(products.findById(id)).thenReturn(Optional.of(product));
        return product;
    }

    private Reply ok(String method, String path, String token, String json) throws Exception {
        Reply reply = call(method, path, token, json);
        assertEquals(200, reply.status(), method + " " + path + " -> " + reply.body());
        return reply;
    }

    private static String cart(String items) {
        return "{\"items\":[" + items + "],\"address\":\"12 Road\",\"slot\":\"Morning\",\"paymentMethod\":\"COD\",\"total\":1}";
    }

    private static String line(String productId, int quantity) {
        return "{\"productId\":\"" + productId + "\",\"quantity\":" + quantity + ",\"price\":1,\"farmerId\":\"id-liar\"}";
    }

    @Test
    void serverPricesTheCartSplitsItByFarmerAndTakesStock() throws Exception {
        String body = ok("POST", "/orders/customer/id-customer", customer, cart(line("p1", 2) + "," + line("p2", 1))).body();
        ArgumentCaptor<Order> saved = ArgumentCaptor.forClass(Order.class);
        verify(orders, times(2)).save(saved.capture());
        Order first = saved.getAllValues().get(0);
        Order second = saved.getAllValues().get(1);
        assertEquals("id-farmer", first.getFarmerId());
        assertEquals("id-farmer2", second.getFarmerId());
        // goods 280: delivery 40 and discount 20 go on the first order
        assertEquals(220.0, first.getTotal());
        assertEquals(80.0, second.getTotal());
        assertEquals(100.0, first.getItems().get(0).getPrice());
        assertEquals(8, tomato.getQuantity());
        assertEquals(4, mango.getQuantity());
        assertTrue(body.contains("\"grandTotal\":300.0") && body.contains("order-id-farmer2"), body);
    }

    @Test
    void cannotOrderMoreThanStockOrUnknownProducts() throws Exception {
        expect(400, "POST", "/orders/customer/id-customer", customer, cart(line("p2", 6)));
        expect(400, "POST", "/orders/customer/id-customer", customer, cart(line("p2", 3) + "," + line("p2", 3)));
        expect(400, "POST", "/orders/customer/id-customer", customer, cart(line("p1", 1) + "," + line("nope", 1)));
        expect(400, "POST", "/orders/customer/id-customer", customer, cart(line("p1", 0)));
        verify(orders, never()).save(any());
        assertEquals(10, tomato.getQuantity());
    }

    private Order placed(String id, OrderStatus status) {
        Order order = order(id, "id-customer", "id-farmer", "id-delivery", status);
        order.setItems(List.of(OrderItem.builder().productId("p1").name("Tomato").quantity(2).price(100).build()));
        order.setTrackingSteps(new ArrayList<>());
        order.setStockReserved(true);
        return order;
    }

    @Test
    void cancellingReturnsStockButOnlyBeforePickup() throws Exception {
        placed("a", OrderStatus.ORDER_PLACED);
        ok("PUT", "/orders/a/status?status=CANCELLED", customer, null);
        assertEquals(12, tomato.getQuantity());
        expect(400, "PUT", "/orders/a/status?status=CANCELLED", customer);
        assertEquals(12, tomato.getQuantity());

        placed("b", OrderStatus.PICKED_UP);
        expect(400, "PUT", "/orders/b/status?status=CANCELLED", customer);
        placed("c", OrderStatus.DELIVERED);
        expect(400, "PUT", "/orders/c/status?status=CANCELLED", farmer);
        placed("d", OrderStatus.CANCELLED);
        expect(400, "POST", "/delivery/orders/d/pickup/generate", delivery);
    }

    @Test
    void profileIsSavedButRoleAndEmailCannotBeChanged() throws Exception {
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        ok("PUT", "/customer/profile", customer,
                "{\"name\":\"New Name\",\"mobile\":\"9111111111\",\"role\":\"ADMIN\",\"email\":\"x@y.z\"}");
        User saved = users.findById("id-customer").orElseThrow();
        assertEquals("New Name", saved.getName());
        assertEquals("9111111111", saved.getMobile());
        assertEquals(RoleType.CUSTOMER, saved.getRole());
        assertEquals("customer@agrilink.test", saved.getEmail());
        expect(400, "PUT", "/customer/profile", customer, "{\"name\":\"\",\"mobile\":\"12\"}");
        assertTrue(ok("GET", "/customer/profile", customer, null).body().contains("New Name"));
    }

    @Test
    void onlyBuyersCanReviewAndTheRatingFollows() throws Exception {
        expect(400, "POST", "/products/p1/reviews", customer, "{\"rating\":5,\"comment\":\"Good\"}");
        expect(403, "POST", "/products/p1/reviews", farmer, "{\"rating\":5,\"comment\":\"Good\"}");
        Order received = placed("o", OrderStatus.DELIVERED);
        when(orders.findByUserId("id-customer")).thenReturn(List.of(received));
        List<ProductReview> stored = new ArrayList<>();
        when(reviews.save(any())).thenAnswer(i -> {
            stored.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(reviews.findByProductId("p1")).thenReturn(stored);
        expect(400, "POST", "/products/p1/reviews", customer, "{\"rating\":9,\"comment\":\"Good\"}");
        ok("POST", "/products/p1/reviews", customer, "{\"rating\":4,\"comment\":\"Good\"}");
        assertEquals("id-customer", stored.get(0).getUserId());
        assertEquals(4.0, tomato.getRating());
        assertEquals(1, tomato.getReviewCount());
    }

    @Test
    void nearbyFarmersAreTheRealOnes() throws Exception {
        User grower = users.findById("id-farmer").orElseThrow();
        when(users.findByRole(RoleType.FARMER)).thenReturn(List.of(grower));
        when(users.findAll()).thenReturn(List.of(grower));
        when(products.findByFarmerId("id-farmer")).thenReturn(List.of(tomato));
        String body = ok("GET", "/customer/farmers/nearby", null, null).body();
        assertTrue(body.contains("\"farmerId\":\"id-farmer\"") && body.contains("\"availableProducts\":1"), body);
        assertTrue(!body.contains("f-1") && !body.contains("Kishore"), body);
    }

    @Test
    void addressesSaveWithoutTheDefaultFlagAndOnlyOneStaysDefault() throws Exception {
        Address old = Address.builder().id("a1").userId("id-customer").name("Home").isDefault(true).build();
        when(addresses.findByUserId("id-customer")).thenReturn(List.of(old));
        when(addresses.save(any())).thenAnswer(i -> i.getArgument(0));
        String plain = ok("POST", "/customer/addresses", customer,
                "{\"name\":\"Home\",\"houseNo\":\"1\",\"street\":\"s\",\"city\":\"c\",\"state\":\"s\",\"pincode\":\"517325\"}").body();
        assertTrue(plain.contains("\"isDefault\":false"), plain);
        assertTrue(old.isDefault());
        String chosen = ok("POST", "/customer/addresses", customer, "{\"name\":\"Office\",\"isDefault\":true}").body();
        assertTrue(chosen.contains("\"isDefault\":true"), chosen);
        assertTrue(!old.isDefault());
    }

    @Test
    void shopCanReadThePricingRules() throws Exception {
        String body = ok("GET", "/settings/public", null, null).body();
        assertTrue(body.contains("\"freeDeliveryAbove\":300.0") && body.contains("\"discount\":20.0"), body);
    }
}
