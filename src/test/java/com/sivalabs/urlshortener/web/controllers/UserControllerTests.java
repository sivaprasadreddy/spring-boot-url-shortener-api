package com.sivalabs.urlshortener.web.controllers;

import static org.assertj.core.api.Assertions.assertThat;

import com.sivalabs.urlshortener.BaseIT;
import com.sivalabs.urlshortener.web.dtos.LoginResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;

@Sql("/test-data.sql")
class UserControllerTests extends BaseIT {

    @Test
    void shouldLoginSuccessfully() {
        var result = restTestClient
                .post()
                .uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                            "email": "admin@gmail.com",
                            "password": "admin"
                        }
                        """)
                .exchange();

        result.expectStatus().isOk().expectBody(LoginResponse.class).value(loginResponse -> {
            assertThat(loginResponse).isNotNull();
            assertThat(loginResponse.token()).isNotEmpty();
            assertThat(loginResponse.expiresAt()).isNotNull();
            assertThat(loginResponse.email()).isEqualTo("admin@gmail.com");
        });
    }

    @Test
    void shouldRegisterUserSuccessfully() {
        var result = restTestClient
                .post()
                .uri("/api/users")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                            "email": "testuser@gmail.com",
                            "password": "secret123",
                            "name": "Test User"
                        }
                        """)
                .exchange();
        result.expectStatus().isEqualTo(HttpStatus.CREATED);
    }
}
