package travel.tripforge.pricing.quotes;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Loyalty owns the tiers (BLUE, SILVER, GOLD, PLATINUM with 0 / 2 / 5 / 10 % in loyalty's {@code loyalty.tiers});
 * pricing's {@code pricing.tier-discounts} must use the same names and the same discounts.
 */
class TierDiscountsTest {

    @Test
    void discountsMirrorLoyaltysTiers() throws Exception {
        StandardEnvironment env = new StandardEnvironment();
        new YamlPropertySourceLoader().load("app", new ClassPathResource("application.yaml"))
                .forEach(env.getPropertySources()::addLast);
        PricingProperties props = Binder.get(env).bind("pricing", PricingProperties.class).get();

        assertThat(props.discount("BLUE")).isEqualByComparingTo("0");
        assertThat(props.discount("SILVER")).isEqualByComparingTo(new BigDecimal("0.02"));
        assertThat(props.discount("GOLD")).isEqualByComparingTo(new BigDecimal("0.05"));
        assertThat(props.discount("PLATINUM")).isEqualByComparingTo(new BigDecimal("0.10"));
    }
}
