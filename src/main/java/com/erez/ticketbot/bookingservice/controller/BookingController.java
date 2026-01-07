package com.erez.ticketbot.bookingservice.controller;

import com.erez.ticketbot.bookingservice.dto.BookingRequest;
import com.erez.ticketbot.bookingservice.dto.BookingResponse;
import com.erez.ticketbot.bookingservice.service.BookingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class BookingController {

    private BookingService bookingService;

    @Autowired
    public BookingController(BookingService bookingService) {

        this.bookingService = bookingService;
    }

    @PostMapping(consumes = "application/json" ,produces = "application/json" ,path = "/booking")
    public BookingResponse createBooking(@RequestBody BookingRequest request){
        BookingResponse bookingResponse;
        bookingResponse = bookingService.createBooking(request);
        return  bookingResponse;
    }


}
