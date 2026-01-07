package com.erez.ticketbot.bookingservice.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Document(collection = "booking_transactions")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingTransaction {

    @Id
    private String id;  // Changed from Long to String for MongoDB

    @Indexed(unique = true)
    @Field("transaction_id")
    private String transactionId;

    @Field("user_id")
    private String userId;  // Changed from Long to String

    @Field("event_id")
    private Long eventId;

    @Field("ticket_count")
    private Long ticketCount;

    @Field("total_price")
    private BigDecimal totalPrice;

    @Field("status")
    private BookingStatus status;

    @Field("order_id")
    private String orderId;  // Changed from Long to String

    @Field("error_message")
    private String errorMessage;

    @CreatedDate
    @Field("created_at")
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Field("updated_at")
    private LocalDateTime updatedAt;

    public enum BookingStatus {
        VALIDATED,      // Booking validated, saga in progress
        COMPENSATED,    // Booking rolled back due to failure
        COMPLETED       // Booking successfully completed
    }
}