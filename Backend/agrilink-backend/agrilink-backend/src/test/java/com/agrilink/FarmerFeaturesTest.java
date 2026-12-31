package com.agrilink;

import com.agrilink.config.DataInitializer;
import com.agrilink.entity.farmer.Farm;
import com.agrilink.entity.order.Order;
import com.agrilink.entity.order.OrderItem;
import com.agrilink.entity.payment.Withdrawal;
import com.agrilink.entity.product.Product;
import com.agrilink.enums.OrderStatus;
import com.agrilink.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FarmerFeaturesTest extends ApiTestBase {

    @Autowired private FarmRepository farms;
    @Autowired private WithdrawalRepository withdrawals;
    @Autowired private CategoryRepository categories;

    @BeforeEach
    void echoSaves() {
        when(farms.save(any())).thenAnswer(i -> i.getArgument(0));
        when(withdrawals.save(any())).thenAnswer(i -> i.getArgument(0));
        when(products.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Reply ok(String method, String path, String token, String json) throws Exception {
        Reply reply = call(method, path, token, json);
        assertEquals(200, reply.status(), method + " " + path + " -> " + reply.body());
        return reply;
    }

    private Product tomato() {
        Product product = Product.builder().id("p1").farmerId("id-farmer").name("Tomato").category("Vegetables")
                .price(30).quantity(5).isSeeded(true).build();
        when(products.findById("p1")).thenReturn(Optional.of(product));
        when(products.findByFarmerId("id-farmer")).thenReturn(List.of(product));
        return product;
    }

    private Order openOrder(OrderStatus status) {
        Order order = order("o1", "id-customer", "id-farmer", null, status);
        order.setItems(List.of(OrderItem.builder().productId("p1").name("Tomato").quantity(2).price(30).build()));
        order.setTrackingSteps(new ArrayList<>());
        when(orders.findByFarmerId("id-farmer")).thenReturn(List.of(order));
        return order;
    }

    @Test
    void restartDoesNotDeleteExistingProducts() throws Exception {
        when(products.count()).thenReturn(3L);
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        new DataInitializer(users, products, categories, farms, mock(PasswordEncoder.class)).run();
        verify(products, never()).deleteAll();
        verify(products, never()).saveAll(any());
    }

    @Test
    void demoFarmerSeesTheirProducts() throws Exception {
        tomato();
        assertTrue(ok("GET", "/products/farmer/id-farmer", farmer, null).body().contains("Tomato"));
    }

    @Test
    void uploadedImagesArePublicButOnlyImagesCanBeUploaded() throws Exception {
        assertEquals(400, upload("evil.html", "text/html").status());
        Reply saved = upload("crop.png", "image/png");
        assertEquals(200, saved.status(), saved.body());
        String name = saved.body().replaceAll(".*/uploads/files/([^\"]+)\".*", "$1");
        try {
            expect(200, "GET", "/uploads/files/" + name, null);
        } finally {
            Files.deleteIfExists(Path.of("uploads", name));
        }
    }

    private Reply upload(String fileName, String type) throws Exception {
        String body = "--x\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
                + "\"\r\nContent-Type: " + type + "\r\n\r\ndata\r\n--x--\r\n";
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/uploads/product-image"))
                .header("Authorization", "Bearer " + farmer)
                .header("Content-Type", "multipart/form-data; boundary=x")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    @Test
    void farmProfileIsStoredOnTheServer() throws Exception {
        Farm farm = Farm.builder().id("f1").farmerId("id-farmer").farmName("Rajesh Organic Farm").build();
        when(farms.findByFarmerId("id-farmer")).thenReturn(Optional.of(farm));
        assertTrue(ok("GET", "/farmer/farm", farmer, null).body().contains("Rajesh Organic Farm"));
        ok("PUT", "/farmer/farm", farmer, "{\"description\":\"New words\",\"contact\":\"9000000000\",\"farmerId\":\"id-other\"}");
        assertEquals("New words", farm.getDescription());
        assertEquals("Rajesh Organic Farm", farm.getFarmName());
        assertEquals("id-farmer", farm.getFarmerId());
        verify(farms).save(farm);
    }

    @Test
    void rejectionReasonIsKept() throws Exception {
        Order order = openOrder(OrderStatus.ORDER_PLACED);
        String body = ok("PUT", "/orders/o1/status?status=CANCELLED&reason=Out+of+stock", farmer, null).body();
        assertTrue(body.contains("Out of stock"), body);
        assertEquals("Out of stock", order.getCancelReason());
    }

    @Test
    void productInAnOpenOrderCannotBeDeletedByItsFarmer() throws Exception {
        tomato();
        openOrder(OrderStatus.ORDER_PLACED);
        expect(400, "DELETE", "/products/p1", farmer);
        verify(products, never()).deleteById(any());
        openOrder(OrderStatus.DELIVERED);
        expect(200, "DELETE", "/products/p1", farmer);
    }

    @Test
    void earningsComeFromDeliveredOrdersAndPayoutsAreLimited() throws Exception {
        Order done = openOrder(OrderStatus.DELIVERED);
        done.setDeliveryTime(Instant.now());
        String body = ok("GET", "/farmer/earnings", farmer, null).body();
        // goods 60, less 15% commission
        assertTrue(body.contains("\"today\":51.0") && body.contains("\"lifetime\":51.0") && body.contains("\"available\":51.0"), body);
        assertTrue(body.contains("\"orderId\":\"o1\""), body);

        expect(400, "POST", "/farmer/withdrawals", farmer, "{\"amount\":500,\"bankDetails\":\"a@upi\"}");
        ok("POST", "/farmer/withdrawals", farmer, "{\"amount\":50,\"bankDetails\":\"a@upi\"}");
        ArgumentCaptor<Withdrawal> saved = ArgumentCaptor.forClass(Withdrawal.class);
        verify(withdrawals).save(saved.capture());
        assertEquals("id-farmer", saved.getValue().getUserId());

        Withdrawal pending = saved.getValue();
        pending.setId("w1");
        when(withdrawals.findByUserId("id-farmer")).thenReturn(List.of(pending));
        expect(400, "POST", "/farmer/withdrawals", farmer, "{\"amount\":50,\"bankDetails\":\"a@upi\"}");

        when(withdrawals.findAll()).thenReturn(List.of(pending));
        when(withdrawals.findById("w1")).thenReturn(Optional.of(pending));
        assertTrue(ok("GET", "/admin/withdrawals", admin, null).body().contains("a@upi"));
        expect(403, "GET", "/admin/withdrawals", farmer);
        expect(200, "PUT", "/admin/withdrawals/w1/pay", admin);
        assertEquals("PAID", pending.getStatus());
    }

    @Test
    void packedOrdersStayOpenToDeliveryPartners() throws Exception {
        Order order = openOrder(OrderStatus.FARMER_ACCEPTED);
        ok("PUT", "/orders/o1/status?status=PACKED", farmer, null);
        when(orders.findByStatus(OrderStatus.PACKED)).thenReturn(List.of(order));
        assertTrue(ok("GET", "/delivery/orders/available", delivery, null).body().contains("\"id\":\"o1\""));
        ok("POST", "/delivery/orders/o1/accept", delivery, null);
        assertEquals(OrderStatus.DELIVERY_ACCEPTED, order.getStatus());
    }
}
