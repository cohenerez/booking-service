package com.erez.ticketbot.bookingservice.service;

import com.erez.ticketbot.bookingservice.client.InventoryServiceClient;
import com.erez.ticketbot.bookingservice.dto.BookingRequest;
import com.erez.ticketbot.bookingservice.dto.BookingResponse;
import com.erez.ticketbot.bookingservice.dto.InventoryResponse;
import com.erez.ticketbot.bookingservice.entity.Customer;
import com.erez.ticketbot.bookingservice.event.BookingEvent;
import com.erez.ticketbot.bookingservice.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;


@Service
@Slf4j
public class BookingService {

    private final CustomerRepository customerRepository;
    private final InventoryServiceClient inventoryServiceClient;
    private final KafkaTemplate<String, BookingEvent> kafkaTemplate;

    @Autowired
    public BookingService(CustomerRepository customerRepository, InventoryServiceClient inventoryServiceClient, KafkaTemplate<String, BookingEvent> kafkaTemplate) {
        this.customerRepository = customerRepository;
        this.inventoryServiceClient = inventoryServiceClient;
        this.kafkaTemplate = kafkaTemplate;
    }


    public BookingResponse createBooking(BookingRequest request) {
        final Customer customer = customerRepository.findById(request.getUserId()).orElse(null);
        if (customer == null) {
            throw new RuntimeException("Customer not found");
        }
        final InventoryResponse inventoryResponse = inventoryServiceClient.getInventory(request.getEventId());
        log.info("Creating booking for event {} ", inventoryResponse);
        if(inventoryResponse.getCapacity() < request.getTicketCount()){
            throw new RuntimeException("Capacity less than required");
        }
        final BookingEvent bookingEvent = createBookingEvent(request,customer,inventoryResponse);
        kafkaTemplate.send("booking", bookingEvent);
        log.info("Booking event sent to kafka {}",bookingEvent);
        
        return BookingResponse.builder()
                .userId(bookingEvent.getUserId())
                .eventId(bookingEvent.getEventId())
                .ticketCount(bookingEvent.getTicketCount())
                .totalPrice(bookingEvent.getTotalPrice())
                .build();
    }

    private BookingEvent createBookingEvent(BookingRequest request, Customer customer, InventoryResponse inventoryResponse) {
       return BookingEvent.builder()
                .userId(customer.getId())
                .eventId(request.getEventId())
                .ticketCount(request.getTicketCount())
                .totalPrice(inventoryResponse.getTicketPrice().multiply(BigDecimal.valueOf(request.getTicketCount())))
                .build();
    }
}
