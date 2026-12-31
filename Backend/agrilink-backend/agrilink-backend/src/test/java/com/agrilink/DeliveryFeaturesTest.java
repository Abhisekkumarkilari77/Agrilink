package com.agrilink;

import com.agrilink.entity.delivery.DeliveryPartner;
import com.agrilink.entity.farmer.Farm;
import com.agrilink.entity.order.Order;
import com.agrilink.enums.OrderStatus;
import com.agrilink.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeliveryFeaturesTest extends ApiTestBase {

    @Autowired private DeliveryPartnerRepository partners;
    @Autowired private FarmRepository farms;

    @BeforeEach
    void echoSaves() {
        when(partners.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Reply ok(String method, String path, String token, String json) throws Exception {
        Reply reply = call(method, path, token, json);
        assertEquals(200, reply.status(), method + " " + path + " -> " + reply.body());
        return reply;
    }

    private Order job(String partnerId, OrderStatus status) {
        Order order = order("o1", "id-customer", "id-farmer", partnerId, status);
        order.setTrackingSteps(new ArrayList<>());
        when(orders.findByStatus(status)).thenReturn(List.of(order));
        return order;
    }

    @Test
    void goingOnlineReachesTheServer() throws Exception {
        assertTrue(ok("GET", "/delivery/status", delivery, null).body().contains("\"online\":false"));
        ok("PUT", "/delivery/status", delivery, "{\"online\":true}");
        ArgumentCaptor<DeliveryPartner> saved = ArgumentCaptor.forClass(DeliveryPartner.class);
        verify(partners).save(saved.capture());
        assertEquals("id-delivery", saved.getValue().getUserId());
        assertTrue(saved.getValue().isOnline());
    }

    @Test
    void rejectedJobLeavesThatPartnersList() throws Exception {
        Order order = job(null, OrderStatus.FARMER_ACCEPTED);
        assertTrue(ok("GET", "/delivery/orders/available", delivery, null).body().contains("\"id\":\"o1\""));
        ok("PUT", "/orders/o1/status?status=REJECTED&reason=Too+far", delivery, null);
        assertTrue(!ok("GET", "/delivery/orders/available", delivery, null).body().contains("\"id\":\"o1\""));
        assertTrue(order.getTrackingSteps().toString().contains("Too far"), order.getTrackingSteps().toString());
        assertEquals(OrderStatus.FARMER_ACCEPTED, order.getStatus());
    }

    @Test
    void earningsAreTheDeliveryFeeOfEachDeliveredOrder() throws Exception {
        Order old = order("o1", "id-customer", "id-farmer", "id-delivery", OrderStatus.DELIVERED);
        old.setDeliveryTime(Instant.now());
        Order priced = order("o2", "id-customer", "id-farmer", "id-delivery", OrderStatus.DELIVERED);
        priced.setDeliveryTime(Instant.now());
        priced.setDeliveryFee(55.0);
        when(orders.findByDeliveryPartnerId("id-delivery")).thenReturn(List.of(old, priced));
        String body = ok("GET", "/delivery/earnings", delivery, null).body();
        assertTrue(body.contains("\"lifetime\":95.0") && body.contains("\"available\":95.0"), body);
        expect(400, "POST", "/delivery/withdrawals", delivery, "{\"amount\":96,\"bankDetails\":\"a@upi\"}");
        expect(403, "GET", "/delivery/earnings", farmer);
    }

    @Test
    void jobsCarryTheFeeAndTheFarmLocation() throws Exception {
        job(null, OrderStatus.FARMER_ACCEPTED);
        when(farms.findByFarmerId("id-farmer")).thenReturn(Optional.of(
                Farm.builder().farmerId("id-farmer").lat("13.0984").lng("77.3982").build()));
        String body = ok("GET", "/orders/o1", delivery, null).body();
        assertTrue(body.contains("\"deliveryFee\":40.0") && body.contains("\"farmerLat\":\"13.0984\""), body);
    }
}
