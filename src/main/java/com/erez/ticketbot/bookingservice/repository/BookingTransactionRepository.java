package com.erez.ticketbot.bookingservice.repository;

import com.erez.ticketbot.bookingservice.entity.BookingTransaction;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BookingTransactionRepository extends MongoRepository<BookingTransaction, String> {
    Optional<BookingTransaction> findByTransactionId(String transactionId);
}