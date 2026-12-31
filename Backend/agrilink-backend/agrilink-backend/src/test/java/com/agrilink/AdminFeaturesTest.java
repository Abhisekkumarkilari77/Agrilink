package com.agrilink;

import com.agrilink.entity.auth.User;
import com.agrilink.entity.admin.Settings;
import com.agrilink.entity.complaint.Complaint;
import com.agrilink.entity.order.Order;
import com.agrilink.entity.order.OrderItem;
import com.agrilink.entity.product.Product;
import com.agrilink.enums.AccountStatus;
import com.agrilink.enums.OrderStatus;
import com.agrilink.enums.RoleType;
import com.agrilink.repository.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminFeaturesTest extends ApiTestBase {

    @Autowired private ComplaintRepository complaints;
    @Autowired private SettingsRepository settings;
    @Autowired private RefundRepository refunds;

    private Order delivered(String id, double total, Instant when) {
        return Order.builder().id(id).userId("id-customer").farmerId("id-farmer").total(total)
                .status(OrderStatus.DELIVERED).deliveryTime(when).createdAt(when)
                .items(List.of(OrderItem.builder().productId("p1").name("Tomato").quantity(2).price(30).build()))
                .build();
    }

    private Reply ok(String method, String path, String token, String json) throws Exception {
        Reply reply = call(method, path, token, json);
        assertEquals(200, reply.status(), method + " " + path + " -> " + reply.body());
        return reply;
    }

    @Test
    void adminSeesEveryUser() throws Exception {
        User shopper = users.findById("id-customer").orElseThrow();
        User grower = users.findById("id-farmer").orElseThrow();
        when(users.findAll()).thenReturn(List.of(shopper, grower));
        String body = ok("GET", "/admin/users", admin, null).body();
        assertTrue(body.contains("customer@agrilink.test") && body.contains("farmer@agrilink.test"), body);
    }

    @Test
    void adminCanSuspendAndDeleteUsers() throws Exception {
        expect(200, "PUT", "/admin/users/id-customer/suspend", admin);
        assertEquals(AccountStatus.SUSPENDED, users.findById("id-customer").orElseThrow().getStatus());
        expect(200, "DELETE", "/admin/users/id-farmer", admin);
        verify(users).delete(any());
        String superAdmin = tokenFor(account("root", RoleType.SUPER_ADMIN, AccountStatus.ACTIVE));
        expect(400, "PUT", "/admin/users/id-root/suspend", superAdmin); // not yourself
        expect(403, "DELETE", "/admin/users/id-root", admin);
    }

    @Test
    void adminSeesAllOrders() throws Exception {
        when(orders.findAll()).thenReturn(List.of(delivered("order-77", 100, Instant.now())));
        assertTrue(ok("GET", "/admin/orders", admin, null).body().contains("order-77"));
        expect(403, "GET", "/admin/orders", customer);
    }

    @Test
    void adminCanDeleteAndHideProducts() throws Exception {
        Product product = Product.builder().id("p1").farmerId("id-farmer").name("Tomato").category("Vegetables").price(30).quantity(5).build();
        when(products.findById("p1")).thenReturn(Optional.of(product));
        when(products.findAll()).thenReturn(List.of(product));
        expect(200, "PUT", "/admin/products/p1/visibility?hidden=true", admin);
        assertEquals("HIDDEN", product.getStatus());
        assertTrue(!call("GET", "/products", null, null).body().contains("Tomato"), "hidden products must not be listed publicly");
        assertTrue(ok("GET", "/admin/products", admin, null).body().contains("Tomato"));
        expect(200, "DELETE", "/products/p1", admin);
        verify(products).deleteById("p1");
    }

    @Test
    void dashboardShowsRealSalesOnly() throws Exception {
        String empty = ok("GET", "/admin/dashboard", admin, null).body();
        assertTrue(empty.contains("\"today\":0.0"), empty);
        when(orders.findAll()).thenReturn(List.of(
                delivered("today", 100, Instant.now()),
                delivered("old", 500, Instant.now().minus(10, ChronoUnit.DAYS))));
        String body = ok("GET", "/admin/dashboard", admin, null).body();
        assertTrue(body.contains("\"today\":100.0") && body.contains("\"weekly\":100.0") && body.contains("\"monthly\":600.0"), body);
    }

    @Test
    void analyticsAndReportsUseRealOrders() throws Exception {
        when(orders.findAll()).thenReturn(List.of(delivered("a", 100, Instant.now())));
        when(products.findAll()).thenReturn(List.of(Product.builder().id("p1").farmerId("id-farmer").category("Vegetables").build()));
        String body = ok("GET", "/admin/analytics", admin, null).body();
        assertTrue(body.contains("Vegetables"), body);
        assertTrue(body.contains("\"gross\":60.0"), "farmer settlement is the value of the items: " + body);
    }

    @Test
    void refundIsOnlyRecordedForMoneyThatWasCollected() throws Exception {
        Order unpaid = order("u", "id-customer", "id-farmer", null, OrderStatus.CANCELLED);
        expect(400, "POST", "/admin/orders/u/refund", admin);
        verify(refunds, never()).save(any());
        Order paid = order("p", "id-customer", "id-farmer", null, OrderStatus.CANCELLED);
        paid.setPaymentStatus("PAID");
        expect(200, "POST", "/admin/orders/p/refund", admin);
        verify(refunds).save(any());
        assertEquals("REFUNDED", paid.getPaymentStatus());
        expect(400, "POST", "/admin/orders/p/refund", admin);
    }

    @Test
    void usersRaiseComplaintsAndAdminsResolveThem() throws Exception {
        ArgumentCaptor<Complaint> saved = ArgumentCaptor.forClass(Complaint.class);
        when(complaints.save(any())).thenAnswer(i -> i.getArgument(0));
        ok("POST", "/complaints", customer, "{\"title\":\"Late\",\"detail\":\"Not here yet\",\"type\":\"ADMIN\",\"userId\":\"id-other\"}");
        verify(complaints).save(saved.capture());
        assertEquals("id-customer", saved.getValue().getUserId());
        assertEquals("CUSTOMER", saved.getValue().getType());
        expect(400, "POST", "/complaints", customer, "{\"title\":\"\",\"detail\":\"\"}");

        Complaint open = saved.getValue();
        open.setId("c1");
        when(complaints.findAll()).thenReturn(List.of(open));
        when(complaints.findById("c1")).thenReturn(Optional.of(open));
        assertTrue(ok("GET", "/admin/complaints", admin, null).body().contains("Not here yet"));
        expect(200, "PUT", "/admin/complaints/c1/resolve", admin);
        assertEquals("RESOLVED", open.getStatus());
    }

    @Test
    void settingsAreSavedOnTheServer() throws Exception {
        when(settings.save(any())).thenAnswer(i -> i.getArgument(0));
        ok("PUT", "/admin/settings", admin, "{\"deliveryCharge\":55,\"commission\":10,\"gst\":5,\"maxRadius\":20}");
        ArgumentCaptor<Settings> saved = ArgumentCaptor.forClass(Settings.class);
        verify(settings).save(saved.capture());
        assertEquals(55.0, saved.getValue().getDeliveryCharge());
        expect(400, "PUT", "/admin/settings", admin, "{\"deliveryCharge\":-1,\"commission\":200,\"gst\":5,\"maxRadius\":20}");
        when(settings.findById("platform")).thenReturn(Optional.of(saved.getValue()));
        assertTrue(ok("GET", "/settings/public", null, null).body().contains("\"deliveryCharge\":55.0"));
    }
}
