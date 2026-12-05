package com.sivalabs.urlshortener.web.controllers;

import static org.assertj.core.api.Assertions.assertThat;

import com.sivalabs.urlshortener.BaseIT;
import com.sivalabs.urlshortener.domain.entities.User;
import com.sivalabs.urlshortener.domain.models.JwtToken;
import com.sivalabs.urlshortener.domain.models.PagedResult;
import com.sivalabs.urlshortener.domain.models.ShortUrlDto;
import com.sivalabs.urlshortener.domain.repositories.ShortUrlRepository;
import com.sivalabs.urlshortener.domain.repositories.UserRepository;
import com.sivalabs.urlshortener.domain.services.JwtTokenHelper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;

@Sql("/test-data.sql")
class UrlShortenerControllerTests extends BaseIT {

    @Autowired
    JwtTokenHelper jwtTokenHelper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ShortUrlRepository shortUrlRepository;

    @Test
    void shouldGetPublicShortenedUrls() {
        var result = restTestClient.get().uri("/api/short-urls").exchange();

        result.expectStatus().isOk().expectBody(PagedResult.class).value(pagedResult -> {
            assertThat(pagedResult).isNotNull();
            assertThat(pagedResult.data()).hasSize(10);
            assertThat(pagedResult.totalElements()).isEqualTo(16);
            assertThat(pagedResult.pageNumber()).isEqualTo(1);
            assertThat(pagedResult.totalPages()).isEqualTo(2);
            assertThat(pagedResult.hasNext()).isTrue();
            assertThat(pagedResult.hasPrevious()).isFalse();
            assertThat(pagedResult.isFirst()).isTrue();
            assertThat(pagedResult.isLast()).isFalse();
        });
    }

    @Test
    void shouldCreateShortUrl() {
        var result = restTestClient
                .post()
                .uri("/api/short-urls")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                            "originalUrl": "https://start.spring.io/"
                        }
                        """)
                .exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.CREATED)
                .expectBody(ShortUrlDto.class)
                .value(shortUrlDto -> {
                    assertThat(shortUrlDto).isNotNull();
                    assertThat(shortUrlDto.id()).isNotNull();
                    assertThat(shortUrlDto.shortKey()).isNotEmpty();
                    assertThat(shortUrlDto.originalUrl()).isEqualTo("https://start.spring.io/");
                    assertThat(shortUrlDto.isPrivate()).isFalse();
                    assertThat(shortUrlDto.clickCount()).isEqualTo(0L);
                    assertThat(shortUrlDto.createdAt()).isNotNull();
                    assertThat(shortUrlDto.expiresAt()).isNotNull();
                });
    }

    @Test
    void shouldRedirectToOriginalUrl() {
        var result = restTestClient.get().uri("/s/docker").exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.FOUND)
                .expectHeader()
                .valueEquals("Location", "https://www.docker.com");
    }

    @Test
    void shouldReturnErrorWhenShortUrlNotFound() {
        var result = restTestClient.get().uri("/s/notfound").exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.FOUND)
                .expectHeader()
                .valueEquals("Location", "http://localhost:4200/not-found");
    }

    @Test
    void shouldShowMyUrlsPage() {
        var result = restTestClient
                .get()
                .uri("/api/my-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("admin@gmail.com"))
                .exchange();

        result.expectStatus().isOk().expectBody(PagedResult.class).value(pagedResult -> {
            assertThat(pagedResult).isNotNull();
            assertThat(pagedResult.data()).hasSize(10);
            assertThat(pagedResult.totalElements()).isEqualTo(18);
            assertThat(pagedResult.pageNumber()).isEqualTo(1);
            assertThat(pagedResult.totalPages()).isEqualTo(2);
            assertThat(pagedResult.hasNext()).isTrue();
            assertThat(pagedResult.hasPrevious()).isFalse();
            assertThat(pagedResult.isFirst()).isTrue();
            assertThat(pagedResult.isLast()).isFalse();
        });
    }

    @Test
    void shouldCreatePrivateShortUrl() {
        var result = restTestClient
                .post()
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("siva@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                            "originalUrl": "https://github.com",
                            "isPrivate": true
                        }
                        """)
                .exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.CREATED)
                .expectBody(ShortUrlDto.class)
                .value(shortUrlDto -> {
                    assertThat(shortUrlDto).isNotNull();
                    assertThat(shortUrlDto.id()).isNotNull();
                    assertThat(shortUrlDto.shortKey()).isNotEmpty();
                    assertThat(shortUrlDto.originalUrl()).isEqualTo("https://github.com");
                    assertThat(shortUrlDto.isPrivate()).isTrue();
                    assertThat(shortUrlDto.clickCount()).isEqualTo(0L);
                    assertThat(shortUrlDto.createdAt()).isNotNull();
                });
    }

    @Test
    void shouldCreateShortUrlWithCustomExpirationDays() {
        var result = restTestClient
                .post()
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("siva@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                            "originalUrl": "https://spring.io",
                            "expirationInDays": 100
                        }
                        """)
                .exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.CREATED)
                .expectBody(ShortUrlDto.class)
                .value(shortUrlDto -> {
                    assertThat(shortUrlDto).isNotNull();
                    assertThat(shortUrlDto.id()).isNotNull();
                    assertThat(shortUrlDto.shortKey()).isNotEmpty();
                    assertThat(shortUrlDto.originalUrl()).isEqualTo("https://spring.io");
                    assertThat(shortUrlDto.isPrivate()).isFalse();
                    assertThat(shortUrlDto.clickCount()).isEqualTo(0L);
                    assertThat(shortUrlDto.createdAt()).isNotNull();
                    assertThat(shortUrlDto.expiresAt()).isNotNull();

                    // Verify expiration date is approximately 100 days from now
                    LocalDateTime now = LocalDateTime.now();
                    LocalDateTime expectedExpiration = now.plusDays(100);
                    assertThat(shortUrlDto.expiresAt())
                            .isBetween(expectedExpiration.minusHours(1), expectedExpiration.plusHours(1));
                });
    }

    @Test
    void shouldGetPaginatedPublicShortenedUrls() {
        var result = restTestClient.get().uri("/api/short-urls?page=2").exchange();

        result.expectStatus().isOk().expectBody(PagedResult.class).value(pagedResult -> {
            assertThat(pagedResult).isNotNull();
            assertThat(pagedResult.data()).hasSize(6); // 16 total, 10 on first page, 6 on second
            assertThat(pagedResult.totalElements()).isEqualTo(16);
            assertThat(pagedResult.pageNumber()).isEqualTo(2);
            assertThat(pagedResult.totalPages()).isEqualTo(2);
            assertThat(pagedResult.hasNext()).isFalse();
            assertThat(pagedResult.hasPrevious()).isTrue();
            assertThat(pagedResult.isFirst()).isFalse();
            assertThat(pagedResult.isLast()).isTrue();
        });
    }

    @Test
    void shouldGetPaginatedMyUrls() {
        var result = restTestClient
                .get()
                .uri("/api/my-urls?page=2")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("admin@gmail.com"))
                .exchange();

        result.expectStatus().isOk().expectBody(PagedResult.class).value(pagedResult -> {
            assertThat(pagedResult).isNotNull();
            assertThat(pagedResult.data()).hasSize(8); // 18 total, 10 on first page, 8 on second
            assertThat(pagedResult.totalElements()).isEqualTo(18);
            assertThat(pagedResult.pageNumber()).isEqualTo(2);
            assertThat(pagedResult.totalPages()).isEqualTo(2);
            assertThat(pagedResult.hasNext()).isFalse();
            assertThat(pagedResult.hasPrevious()).isTrue();
            assertThat(pagedResult.isFirst()).isFalse();
            assertThat(pagedResult.isLast()).isTrue();
        });
    }

    @Test
    void shouldAccessPrivateShortUrlByOwner() {
        // 'spring' is a private URL owned by admin (user ID 1)
        var result = restTestClient
                .get()
                .uri("/s/spring")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("admin@gmail.com"))
                .exchange();

        result.expectStatus().isEqualTo(HttpStatus.FOUND).expectHeader().valueEquals("Location", "https://spring.io");
    }

    @Test
    void shouldNotAccessPrivateShortUrlByNonOwner() {
        // 'w3scho' is a private URL owned by admin (user ID 1)
        var result = restTestClient
                .get()
                .uri("/s/w3scho")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("siva@gmail.com"))
                .exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.FOUND)
                .expectHeader()
                .valueEquals("Location", "http://localhost:4200/not-found");
    }

    @Test
    void adminShouldBeAbleToDeleteUrlsOfOwnAndOthers() {
        var result = restTestClient
                .method(HttpMethod.DELETE)
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("admin@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                        "ids": [1, 5]
                        }
                        """)
                .exchange();

        result.expectStatus().isEqualTo(HttpStatus.OK);
        assertThat(shortUrlRepository.existsById(1L)).isFalse();
        assertThat(shortUrlRepository.existsById(5L)).isFalse();
    }

    @Test
    void normalUserShouldBeAbleToDeleteOwnUrls() {
        // First, let's verify that the URLs we want to test with exist
        // These should be URLs created by siva (user ID 2)
        assertThat(shortUrlRepository.existsById(5L)).isTrue();
        assertThat(shortUrlRepository.existsById(6L)).isTrue();

        // Try to delete URLs as siva (user ID 2)
        var result = restTestClient
                .method(HttpMethod.DELETE)
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("siva@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                        "ids": [5, 6]
                        }
                        """)
                .exchange();

        result.expectStatus().isEqualTo(HttpStatus.OK);

        // Verify the URLs are deleted
        assertThat(shortUrlRepository.existsById(5L)).isFalse();
        assertThat(shortUrlRepository.existsById(6L)).isFalse();
    }

    @Test
    void normalUsersShouldNotDeleteUrlsOfOtherUsers() {
        // First, let's verify that the URLs we want to test with exist
        // These should be URLs created by admin (user ID 1)
        assertThat(shortUrlRepository.existsById(1L)).isTrue();
        assertThat(shortUrlRepository.existsById(2L)).isTrue();
        assertThat(shortUrlRepository.existsById(3L)).isTrue();

        // Try to delete URLs created by admin (user ID 1) as siva (user ID 2)
        var result = restTestClient
                .method(HttpMethod.DELETE)
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("siva@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                        "ids": [1, 2, 3]
                        }
                        """)
                .exchange();

        result.expectStatus().isEqualTo(HttpStatus.FORBIDDEN);

        // Verify the URLs still exist
        assertThat(shortUrlRepository.existsById(1L)).isTrue();
        assertThat(shortUrlRepository.existsById(2L)).isTrue();
        assertThat(shortUrlRepository.existsById(3L)).isTrue();
    }

    @Test
    void shouldReturnBadRequestWhenDeletingWithEmptyIds() {
        long countBefore = shortUrlRepository.count();

        var result = restTestClient
                .method(HttpMethod.DELETE)
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("admin@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                        "ids": []
                        }
                        """)
                .exchange();

        result.expectStatus().isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(shortUrlRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void shouldReturnBadRequestWhenDeletingWithoutIds() {
        var result = restTestClient
                .method(HttpMethod.DELETE)
                .uri("/api/short-urls")
                .header(HttpHeaders.AUTHORIZATION, getJwtTokenHeaderValue("admin@gmail.com"))
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .exchange();

        result.expectStatus().isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void shouldHandleInvalidUrl() {
        // Configure the application to validate URLs
        // This test assumes URL validation is enabled in the application properties
        var result = restTestClient
                .post()
                .uri("/api/short-urls")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                            "originalUrl": "invalid-url"
                        }
                        """)
                .exchange();

        // The response should have a bad request status
        result.expectStatus().isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void shouldNotAccessExpiredShortUrl() {
        // 'medium' has an expiration date set in test-data.sql
        // We need to modify it to be expired

        // First, find the ShortUrl with shortKey 'medium'
        var shortUrl = shortUrlRepository.findByShortKey("medium").orElseThrow();

        // Set the expiration date to the past
        shortUrl.setExpiresAt(LocalDateTime.now().minusDays(1));
        shortUrlRepository.save(shortUrl);

        // Now try to access it
        var result = restTestClient.get().uri("/s/medium").exchange();

        result.expectStatus()
                .isEqualTo(HttpStatus.FOUND)
                .expectHeader()
                .valueEquals("Location", "http://localhost:4200/not-found");
    }

    private String getJwtTokenHeaderValue(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        JwtToken jwtToken = jwtTokenHelper.generateToken(user);
        return "Bearer " + jwtToken.token();
    }
}
