package travel.tripforge.pricing.quotes;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

/**
 * Pricing rules.
 *
 * @param currency      the currency quotes are made in
 * @param quoteTtl      how long a quote can be read back with GET /quotes/{id}
 * @param rules         tax rate and flat fee per item type
 * @param tierDiscounts discount on the base fare per loyalty tier (0.10 = 10%)
 */
@ConfigurationProperties("pricing")
public record PricingProperties(
        @DefaultValue("USD") String currency,
        @DefaultValue("30m") Duration quoteTtl,
        Map<ItemType, Rule> rules,
        Map<String, BigDecimal> tierDiscounts) {

    public PricingProperties {
        rules = rules == null ? Map.of() : Map.copyOf(rules);
        tierDiscounts = tierDiscounts == null ? Map.of() : Map.copyOf(tierDiscounts);
    }

    /**
     * @param taxRate taxes as a share of the discounted base (0.12 = 12%)
     * @param fee     flat service fee per quoted item, in {@code currency}
     */
    public record Rule(@DefaultValue("0") BigDecimal taxRate, @DefaultValue("0") BigDecimal fee) {
    }

    public Rule rule(ItemType type) {
        return rules.getOrDefault(type, new Rule(BigDecimal.ZERO, BigDecimal.ZERO));
    }

    public BigDecimal discount(String tier) {
        return tier == null ? BigDecimal.ZERO : tierDiscounts.getOrDefault(tier, BigDecimal.ZERO);
    }
}
