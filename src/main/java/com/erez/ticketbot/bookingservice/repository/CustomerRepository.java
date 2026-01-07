package com.erez.ticketbot.bookingservice.repository;

import com.erez.ticketbot.bookingservice.entity.Customer;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends MongoRepository<Customer, String> {

}