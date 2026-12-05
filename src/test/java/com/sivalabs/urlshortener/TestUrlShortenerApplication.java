package com.sivalabs.urlshortener;

import org.springframework.boot.SpringApplication;

public class TestUrlShortenerApplication {

    static void main(String[] args) {
        System.setProperty("spring.docker.compose.enabled", "false");

        SpringApplication.from(UrlShortenerApplication::main)
                .with(TestcontainersConfiguration.class)
                .run(args);
    }
}
