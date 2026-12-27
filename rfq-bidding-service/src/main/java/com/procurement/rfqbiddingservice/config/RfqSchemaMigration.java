package com.procurement.rfqbiddingservice.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Backfills additive RFQ columns for databases created before the auction feature.
 * The SQL is idempotent, so it is safe for every service start until Flyway owns it.
 */
@Configuration
@RequiredArgsConstructor
@Slf4j
public class RfqSchemaMigration {
    private final JdbcTemplate jdbcTemplate;

    @Bean
    ApplicationRunner ensureRfqAuctionColumns() {
        return args -> {
            jdbcTemplate.execute("ALTER TABLE rfq ADD COLUMN IF NOT EXISTS sealed_bidding BOOLEAN NOT NULL DEFAULT FALSE");
            log.info("Verified RFQ sealed_bidding schema column");
        };
    }
}
