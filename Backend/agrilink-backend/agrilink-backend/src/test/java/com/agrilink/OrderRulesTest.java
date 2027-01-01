package com.agrilink;

import com.agrilink.entity.order.Order;
import com.agrilink.entity.payment.Payment;
import com.agrilink.enums.OrderStatus;
import com.agrilink.enums.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/** An order only moves forward, and it is paid in cash at the door. */
class OrderRulesTest extends ApiTestBase {

    private Order mine(OrderStatus status) {
        Order order = order("o1", "id-customer", "id-farmer", "id-delivery", status);
        order.setItems(new ArrayList<>());
        return order;
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CANCELLED", "DELIVERED", "DELIVERY_ACCEPTED", "PICKED_UP",
            "IN_TRANSIT", "OUT_FOR_DELIVERY", "FARMER_ACCEPTED", "PACKED"})
    void farmerCannotAcceptAnOrderThatHasMovedOn(OrderStatus status) throws Exception {
        Order order = mine(status);
        expect(400, "PUT", "/farmer/orders/o1/accept", farmer);
        expect(400, "PUT", "/orders/o1/status?status=FARMER_ACCEPTED", farmer);
        assertEquals(status, order.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"ORDER_PLACED", "PICKED_UP", "OUT_FOR_DELIVERY"})
    void farmerCanOnlyPackAnAcceptedOrder(OrderStatus status) throws Exception {
        Order order = mine(status);
        expect(400, "PUT", "/orders/o1/status?status=PACKED", farmer);
        assertEquals(status, order.getStatus());
    }

    @Test
    void farmerStillAcceptsAndPacksANewOrder() throws Exception {
        Order order = mine(OrderStatus.ORDER_PLACED);
        expect(200, "PUT", "/farmer/orders/o1/accept", farmer);
        expect(200, "PUT", "/orders/o1/status?status=PACKED", farmer);
        assertEquals(OrderStatus.PACKED, order.getStatus());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"UPI", "CARD", "NET_BANKING", "WALLET"})
    void onlyCashIsTaken(String method) throws Exception {
        when(products.findById("p1")).thenReturn(java.util.Optional.of(com.agrilink.entity.product.Product.builder()
                .id("p1").name("Tomato").farmerId("id-farmer").price(30).quantity(10).build()));
        Order order = mine(OrderStatus.OUT_FOR_DELIVERY);
        order.setOtpVerified(true);
        expect(400, "POST", "/delivery/orders/o1/complete?paymentMethod=" + method, delivery);
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, order.getStatus());
        expect(400, "POST", "/payments/initiate", customer,
                "{\"orderId\":\"o1\",\"amount\":100,\"method\":\"" + method + "\"}");
        expect(400, "POST", "/orders/customer/id-customer", customer,
                "{\"items\":[{\"productId\":\"p1\",\"quantity\":1,\"price\":1}],\"address\":\"a\",\"slot\":\"s\","
                        + "\"paymentMethod\":\"" + method + "\",\"total\":1}");
    }

    @Test
    void collectingCashMarksThePaymentRecordPaid() throws Exception {
        Order order = mine(OrderStatus.OUT_FOR_DELIVERY);
        order.setOtpVerified(true);
        Payment payment = Payment.builder().id("pay1").orderId("o1").userId("id-customer").amount(100.0)
                .method("COD").status(PaymentStatus.PENDING).build();
        when(payments.findByUserId("id-customer")).thenReturn(List.of(payment));
        expect(200, "POST", "/delivery/orders/o1/complete?paymentMethod=COD", delivery);
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
        assertEquals(100.0, order.getAmountPaid());
    }
}
