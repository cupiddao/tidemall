package com.tidemall.app.indexer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.tidemall")
@EntityScan("com.tidemall")
@EnableJpaRepositories("com.tidemall")
@EnableScheduling
public class MallChainIndexerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallChainIndexerApplication.class, args);
    }
}
