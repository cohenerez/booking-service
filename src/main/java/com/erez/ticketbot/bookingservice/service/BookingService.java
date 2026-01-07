package com.erez.ticketbot.bookingservice.service;

import com.erez.ticketbot.bookingservice.client.InventoryServiceClient;
import com.erez.ticketbot.bookingservice.dto.BookingRequest;
import com.erez.ticketbot.bookingservice.dto.BookingResponse;
import com.erez.ticketbot.bookingservice.dto.InventoryResponse;
import com.erez.ticketbot.bookingservice.entity.BookingTransaction;
import com.erez.ticketbot.bookingservice.entity.Customer;
import com.erez.ticketbot.bookingservice.event.BookingEvent;
import com.erez.ticketbot.bookingservice.repository.BookingTransactionRepository;
import com.erez.ticketbot.bookingservice.repository.CustomerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@Slf4j
public class BookingService {

    private final CustomerRepository customerRepository;
    private final InventoryServiceClient inventoryServiceClient;
    private final KafkaTemplate<String, BookingEvent> kafkaTemplate;
    private final BookingTransactionRepository bookingTransactionRepository;

    @Autowired
    public BookingService(CustomerRepository customerRepository,InventoryServiceClient inventoryServiceClient,KafkaTemplate<String, BookingEvent> kafkaTemplate, BookingTransactionRepository bookingTransactionRepository) {

        this.customerRepository = customerRepository;
        this.inventoryServiceClient = inventoryServiceClient;
        this.kafkaTemplate = kafkaTemplate;
        this.bookingTransactionRepository = bookingTransactionRepository;
    }

    @Transactional
    public BookingResponse createBooking(BookingRequest request) {
        String transactionId = UUID.randomUUID().toString();

        try {

            final Customer customer = customerRepository.findById(request.getUserId())
                    .orElseThrow(() -> new RuntimeException("Customer not found: " + request.getUserId()));

            final InventoryResponse inventoryResponse = inventoryServiceClient.getInventory(request.getEventId());
            log.info("Validating booking for event {} ", inventoryResponse);

            if(inventoryResponse.getCapacity() < request.getTicketCount()){
                throw new RuntimeException("Insufficient capacity. Available: " + inventoryResponse.getCapacity() + ", Requested: " + request.getTicketCount());

            }


            BigDecimal totalPrice = inventoryResponse.getTicketPrice().multiply(BigDecimal.valueOf(request.getTicketCount()));

            // Store booking transaction in MongoDB for compensation tracking
            BookingTransaction bookingTransaction = BookingTransaction.builder()
                    .transactionId(transactionId)
                    .userId(customer.getId())  // Now String
                    .eventId(request.getEventId())
                    .ticketCount(request.getTicketCount())
                    .totalPrice(totalPrice)
                    .status(BookingTransaction.BookingStatus.VALIDATED)
                    .build();

            bookingTransactionRepository.save(bookingTransaction);
            log.info("Booking transaction stored in MongoDB for transaction: {}", transactionId);

            // Create and publish BookingValidated event for InventoryService to listen
            final BookingEvent bookingEvent = new BookingEvent(
                    transactionId,
                    customer.getId(),
                    request.getEventId(),
                    request.getTicketCount(),
                    totalPrice,
                    BookingEvent.EventType.BOOKING_VALIDATED
            );

            kafkaTemplate.send("booking", bookingEvent);
            log.info("Booking validated and event published: {}", bookingEvent);

            return BookingResponse.builder()
                    .userId(bookingEvent.userId())  // String
                    .eventId(bookingEvent.eventId())  // Long
                    .ticketCount(bookingEvent.ticketCount())
                    .totalPrice(bookingEvent.totalPrice())
                    .build();

        } catch (Exception e) {
            log.error("Booking validation failed for transaction: {}", transactionId, e);

            // Publish failure event
            BookingEvent failureEvent = BookingEvent.failure(
                    transactionId,
                    request.getUserId(),  // String
                    request.getEventId(),  // Long
                    BookingEvent.EventType.BOOKING_FAILED,
                    e.getMessage()
            );

            kafkaTemplate.send("booking", failureEvent);

            throw new RuntimeException("Booking failed: " + e.getMessage());
        }
    }

    @KafkaListener(topics = "inventory-reserved", groupId = "booking-compensation")
    @Transactional
    public void handleInventoryEvent(BookingEvent event) {
        if (event.eventType() == BookingEvent.EventType.INVENTORY_RESERVATION_FAILED) {
            log.info("Inventory reservation failed, compensating booking for transaction: {}",
                    event.transactionId());

            // Retrieve booking transaction from MongoDB
            BookingTransaction bookingTransaction = bookingTransactionRepository
                    .findByTransactionId(event.transactionId())
                    .orElse(null);

            if (bookingTransaction != null) {
                log.info("Cleaning up booking state for transaction: {}", event.transactionId());
                log.info("Booking details - User: {}, Event: {}, Tickets: {}, Total: ${}",
                        bookingTransaction.getUserId(),
                        bookingTransaction.getEventId(),
                        bookingTransaction.getTicketCount(),
                        bookingTransaction.getTotalPrice());

                // Update booking status to COMPENSATED in MongoDB
                bookingTransaction.setStatus(BookingTransaction.BookingStatus.COMPENSATED);
                bookingTransaction.setErrorMessage(event.errorMessage());
                bookingTransactionRepository.save(bookingTransaction);

                log.info("Booking transaction marked as COMPENSATED in MongoDB");

                // PRODUCTION CLEANUP ACTIONS:
                sendCancellationNotification(bookingTransaction);
                releasePaymentHold(bookingTransaction);
                updateCustomerHistory(bookingTransaction, "CANCELLED");
                logAuditTrail(bookingTransaction, "Booking compensated due to inventory failure");
                updateMetrics(bookingTransaction, "COMPENSATION");

                log.info("All cleanup actions completed for transaction: {}", event.transactionId());
            } else {
                log.warn("No booking transaction found in MongoDB for transaction: {}",
                        event.transactionId());
            }

            BookingEvent compensationEvent = BookingEvent.compensation(
                    event.transactionId(),
                    BookingEvent.EventType.BOOKING_COMPENSATED
            );

            kafkaTemplate.send("booking", compensationEvent);
            log.info("Booking compensation completed for transaction: {}", event.transactionId());
        }
    }

    /**
     * Listen for order events to finalize or compensate booking
     */
    @KafkaListener(topics = "order-created", groupId = "booking-compensation-from-order")
    @Transactional
    public void handleOrderEvent(BookingEvent event) {
        if (event.eventType() == BookingEvent.EventType.ORDER_CREATION_FAILED) {
            log.info("Order creation failed, starting compensation chain for transaction: {}",
                    event.transactionId());

            // First, compensate inventory
            BookingEvent compensateInventory = BookingEvent.compensateInventory(
                    event.transactionId(),
                    event.userId(),  // String
                    event.eventId(),  // Long
                    event.ticketCount()
            );

            kafkaTemplate.send("inventory-compensate", compensateInventory);
            log.info("Sent COMPENSATE_INVENTORY event for transaction: {}", event.transactionId());

        } else if (event.eventType() == BookingEvent.EventType.ORDER_CREATED) {
            // Order was created successfully - finalize booking
            BookingTransaction bookingTransaction = bookingTransactionRepository
                    .findByTransactionId(event.transactionId())
                    .orElse(null);

            if (bookingTransaction != null) {
                log.info("Order created successfully, finalizing booking for transaction: {}",
                        event.transactionId());

                // Update booking status to COMPLETED in MongoDB
                bookingTransaction.setStatus(BookingTransaction.BookingStatus.COMPLETED);
                bookingTransaction.setOrderId(event.orderId());  // String
                bookingTransactionRepository.save(bookingTransaction);

                log.info("Booking transaction marked as COMPLETED in MongoDB");

                // PRODUCTION COMPLETION ACTIONS:
                sendConfirmationEmail(bookingTransaction);
                String confirmationNumber = generateConfirmationNumber(bookingTransaction);
                log.info("Booking confirmation number generated: {}", confirmationNumber);
                updateLoyaltyPoints(bookingTransaction);
                sendBookingDetails(bookingTransaction);
                updateMetrics(bookingTransaction, "COMPLETED");

                log.info("Booking completed successfully for transaction: {}", event.transactionId());
            }
        }
    }

    // Helper methods - Production implementations would go here

    private void sendCancellationNotification(BookingTransaction booking) {
        log.info("Sending cancellation notification to user: {}", booking.getUserId());
        // TODO: Implement email/SMS notification
        // emailService.sendCancellation(booking);
    }

    private void releasePaymentHold(BookingTransaction booking) {
        log.info("Releasing payment hold for booking: {}", booking.getTransactionId());
        // TODO: Implement payment service call
        // paymentService.releaseHold(booking.getTransactionId());
    }

    private void updateCustomerHistory(BookingTransaction booking, String status) {
        log.info("Updating customer history - User: {}, Status: {}", booking.getUserId(), status);
        // TODO: Update customer booking history in MongoDB
        // Could be a separate collection: booking_history
    }

    private void logAuditTrail(BookingTransaction booking, String action) {
        log.info("Audit: Transaction: {}, Action: {}, User: {}, Event: {}",
                booking.getTransactionId(), action, booking.getUserId(), booking.getEventId());
        // TODO: Store in audit log collection in MongoDB
        // auditRepository.save(new AuditLog(booking, action));
    }

    private void updateMetrics(BookingTransaction booking, String outcome) {
        log.info("Updating metrics - Transaction: {}, Outcome: {}", booking.getTransactionId(), outcome);
        // TODO: Send metrics to monitoring system (Prometheus, DataDog, etc.)
        // metricsService.track("booking." + outcome.toLowerCase(), booking);
    }

    private void sendConfirmationEmail(BookingTransaction booking) {
        log.info("Sending confirmation email to user: {}", booking.getUserId());
        // TODO: Implement email service
        // emailService.sendConfirmation(booking);
    }

    private String generateConfirmationNumber(BookingTransaction booking) {
        // Use MongoDB's String ID in confirmation number
        String confirmationNumber = "BK-" + booking.getId() + "-" +
                UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        // TODO: Store confirmation number in booking document
        // booking.setConfirmationNumber(confirmationNumber);
        // bookingTransactionRepository.save(booking);
        return confirmationNumber;
    }

    private void updateLoyaltyPoints(BookingTransaction booking) {
        log.info("Updating loyalty points for user: {}", booking.getUserId());
        // TODO: Calculate and update loyalty points in customer document
        // Customer customer = customerRepository.findById(booking.getUserId()).orElse(null);
        // if (customer != null) {
        //     customer.setLoyaltyPoints(customer.getLoyaltyPoints() + calculatePoints(booking));
        //     customerRepository.save(customer);
        // }
    }

    private void sendBookingDetails(BookingTransaction booking) {
        log.info("Sending booking details to user: {}", booking.getUserId());
        // TODO: Send detailed booking information
        // notificationService.sendBookingDetails(booking);
    }
}