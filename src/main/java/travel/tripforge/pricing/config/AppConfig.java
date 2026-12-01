package travel.tripforge.pricing.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Spring Cache on Redis (spring.cache.*) for exchange rates and loyalty tiers. */
@Configuration
@EnableCaching
public class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
