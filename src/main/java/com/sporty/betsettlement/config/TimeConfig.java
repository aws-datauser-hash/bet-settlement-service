package com.sporty.betsettlement.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TimeConfig {

    /**
     * The clock that timestamps settlements. It is injected so tests can use a fixed one.
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
