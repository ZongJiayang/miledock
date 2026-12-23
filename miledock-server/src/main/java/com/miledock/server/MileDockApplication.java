package com.miledock.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** MileDock 服务入口。 */
@SpringBootApplication(scanBasePackages = "com.miledock")
public class MileDockApplication {
    public static void main(String[] args) {
        SpringApplication.run(MileDockApplication.class, args);
    }
}
