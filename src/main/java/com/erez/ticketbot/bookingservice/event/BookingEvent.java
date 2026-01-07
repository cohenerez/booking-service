package com.erez.ticketbot.bookingservice.event;

import java.math.BigDecimal;

public record BookingEvent(
        String transactionId,
        String userId,
        Long eventId,
        Long ticketCount,
        BigDecimal totalPrice,
        EventType eventType,
        String orderId,
        String errorMessage
) {

    public BookingEvent(String transactionId, String userId, Long eventId,Long ticketCount, BigDecimal totalPrice, EventType eventType) {

        this(transactionId, userId, eventId, ticketCount, totalPrice, eventType, null, null);
    }


    public static BookingEvent failure(String transactionId, String userId, Long eventId, EventType eventType, String errorMessage) {

        return new BookingEvent(transactionId, userId, eventId, null, null, eventType, null, errorMessage);
    }


    public static BookingEvent compensation(String transactionId, EventType eventType) {
        return new BookingEvent(transactionId, null, null, null, null, eventType, null, null);
    }


    public static BookingEvent compensateInventory(String transactionId, String userId,    Long eventId, Long ticketCount) {

        return new BookingEvent(transactionId, userId, eventId, ticketCount, null,  EventType.COMPENSATE_INVENTORY, null, null);

    }


    public static BookingEvent orderCreated(String transactionId, String orderId) {
        return new BookingEvent(transactionId, null, null, null, null,  EventType.ORDER_CREATED, orderId, null);

    }


    public static BookingEvent orderFailed(String transactionId, String errorMessage) {
        return new BookingEvent(transactionId, null, null, null, null,   EventType.ORDER_CREATION_FAILED, null, errorMessage);

    }

    public enum EventType {

        BOOKING_VALIDATED,
        BOOKING_FAILED,
        BOOKING_COMPENSATED,
        INVENTORY_RESERVED,
        INVENTORY_RESERVATION_FAILED,
        COMPENSATE_INVENTORY,
        INVENTORY_COMPENSATED,

        // Order events
        ORDER_CREATED,
        ORDER_CREATION_FAILED,
        COMPENSATE_ORDER,
        ORDER_COMPENSATED
    }
}