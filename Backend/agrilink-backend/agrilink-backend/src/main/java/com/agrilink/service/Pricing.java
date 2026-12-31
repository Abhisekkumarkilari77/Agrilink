package com.agrilink.service;

/** The shop's price rules. The server applies them; the cart only displays them. */
public final class Pricing {

    public static final double FREE_DELIVERY_ABOVE = 300;
    public static final double DISCOUNT = 20;
    public static final double DISCOUNT_ABOVE = 150;

    private Pricing() {
    }
}
