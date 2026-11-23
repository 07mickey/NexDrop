package com.nexdrop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System.
 * Main Spring Boot Application Entry Point.
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class NexDropApplication {

    public static void main(String[] args) {
        SpringApplication.run(NexDropApplication.class, args);
    }
}

