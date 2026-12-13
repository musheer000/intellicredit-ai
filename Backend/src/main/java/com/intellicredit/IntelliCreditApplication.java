package com.intellicredit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class IntelliCreditApplication {

    public static void main(String[] args) {
        SpringApplication.run(IntelliCreditApplication.class, args);
    }
}
