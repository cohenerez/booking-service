package com.erez.ticketbot.bookingservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BookingResponse {
    private String userId;
    private Long eventId;
    private Long ticketCount;
    private BigDecimal totalPrice;
    private String transactionId;
    private String status;
}
