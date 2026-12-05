package com.miledock.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication(scanBasePackages = "com.miledock")
public class MileDockApplication {
    public static void main(String[] args) { SpringApplication.run(MileDockApplication.class, args); }
}
