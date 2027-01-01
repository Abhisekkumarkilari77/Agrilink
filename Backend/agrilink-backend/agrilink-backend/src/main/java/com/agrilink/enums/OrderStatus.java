package com.agrilink.enums;

public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PACKED,
    ASSIGNED,
    ACCEPTED,
    REACHED_FARMER,
    PICKED_UP,
    IN_TRANSIT,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED,
    REJECTED,
    ORDER_PLACED,
    FARMER_ACCEPTED,
    DELIVERY_ACCEPTED;

    /** A new order the farmer has not answered yet. */
    public boolean awaitsFarmer() {
        return this == ORDER_PLACED || this == PENDING || this == CONFIRMED;
    }
}
