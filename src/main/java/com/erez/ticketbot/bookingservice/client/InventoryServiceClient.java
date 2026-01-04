package com.erez.ticketbot.bookingservice.client;

import com.erez.ticketbot.bookingservice.dto.InventoryResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class InventoryServiceClient {

    @Value("${inventory.service.url}")
    public String inventoryServiceUrl;
    public InventoryServiceClient() {
    }

    public InventoryResponse getInventory(final Long eventId){
        final RestTemplate restTemplate = new RestTemplate();
        return restTemplate.getForObject(this.inventoryServiceUrl+"/event/"+eventId, InventoryResponse.class);


    }
}
