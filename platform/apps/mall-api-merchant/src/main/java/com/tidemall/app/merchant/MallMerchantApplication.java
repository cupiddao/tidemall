package com.tidemall.app.merchant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.tidemall")
@EntityScan("com.tidemall")
@EnableJpaRepositories("com.tidemall")
public class MallMerchantApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallMerchantApplication.class, args);
    }
}
