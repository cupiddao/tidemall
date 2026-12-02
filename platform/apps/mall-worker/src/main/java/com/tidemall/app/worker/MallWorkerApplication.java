package com.tidemall.app.worker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.tidemall")
@EntityScan("com.tidemall")
@EnableJpaRepositories("com.tidemall")
@EnableScheduling
public class MallWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallWorkerApplication.class, args);
    }
}
