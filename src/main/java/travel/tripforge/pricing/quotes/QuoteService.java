package travel.tripforge.pricing.quotes;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import travel.tripforge.pricing.clients.CurrencyClient;
import travel.tripforge.pricing.clients.LoyaltyClient;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Prices items for a customer: the fare converted into the quote currency, minus the loyalty tier discount,
 * plus taxes and the service fee.
 */
@Service
public class QuoteService {

    private static final Logger log = LoggerFactory.getLogger(QuoteService.class);

    private final PricingProperties properties;
    private final CurrencyClient currency;
    private final LoyaltyClient loyalty;
    private final QuoteStore store;
    private final Clock clock;

    public QuoteService(PricingProperties properties, CurrencyClient currency, LoyaltyClient loyalty,
                        QuoteStore store, Clock clock) {
        this.properties = properties;
        this.currency = currency;
        this.loyalty = loyalty;
        this.store = store;
        this.clock = clock;
    }

    /** An item to price: its base fare per unit in its own currency, and how many units. */
    public record Item(ItemType type, String itemId, BigDecimal fare, String currency, int units) {
    }

    public static class UnsupportedCurrency extends RuntimeException {
        public UnsupportedCurrency(String code) {
            super("No exchange rate for " + code);
        }
    }

    /** A quote in the default currency ({@code pricing.currency}). */
    public Quote quote(String customerId, List<Item> items) {
        return quote(customerId, null, items);
    }

    /**
     * @param quoteIn the currency to quote in (booking asks for the booking's currency); null for the default.
     *                Fees are set in the default currency and converted like the fares.
     */
    public Quote quote(String customerId, String quoteIn, List<Item> items) {
        String quoteCurrency = quoteIn == null || quoteIn.isBlank() ? properties.currency()
                : quoteIn.toUpperCase(Locale.ROOT);
        boolean convertFees = !quoteCurrency.equals(properties.currency());
        CurrencyClient.Rates rates = convertFees || needsConversion(items, quoteCurrency)
                ? currency.rates(quoteCurrency) : null;
        String tier = tierOf(customerId);
        BigDecimal discountRate = properties.discount(tier);

        List<Quote.Line> lines = items.stream().map(item -> {
            String fareCurrency = item.currency().toUpperCase(Locale.ROOT);
            BigDecimal unitPrice = money(toQuoteCurrency(item.fare(), fareCurrency, quoteCurrency, rates));
            BigDecimal base = money(unitPrice.multiply(BigDecimal.valueOf(item.units())));
            BigDecimal discount = money(base.multiply(discountRate));
            PricingProperties.Rule rule = properties.rule(item.type());
            BigDecimal taxes = money(base.subtract(discount).multiply(rule.taxRate()));
            BigDecimal fees = money(toQuoteCurrency(rule.fee(), properties.currency(), quoteCurrency, rates));
            BigDecimal total = base.subtract(discount).add(taxes).add(fees);
            return new Quote.Line(item.type(), item.itemId(), item.units(), item.fare(), fareCurrency,
                    unitPrice, base, discount, taxes, fees, total);
        }).toList();

        BigDecimal total = lines.stream().map(Quote.Line::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        Instant now = clock.instant();
        Quote quote = new Quote(UUID.randomUUID(), customerId, quoteCurrency, tier, lines, total,
                now, now.plus(properties.quoteTtl()));
        store.save(quote, properties.quoteTtl());
        return quote;
    }

    public Optional<Quote> find(UUID id) {
        return store.find(id);
    }

    private static boolean needsConversion(List<Item> items, String quoteCurrency) {
        return items.stream().anyMatch(i -> !i.currency().equalsIgnoreCase(quoteCurrency));
    }

    private static BigDecimal toQuoteCurrency(BigDecimal fare, String fareCurrency, String quoteCurrency,
                                              CurrencyClient.Rates rates) {
        if (fareCurrency.equals(quoteCurrency)) {
            return fare;
        }
        BigDecimal perQuoteUnit = rates.rates().get(fareCurrency);
        if (perQuoteUnit == null || perQuoteUnit.signum() <= 0) {
            throw new UnsupportedCurrency(fareCurrency);
        }
        return fare.divide(perQuoteUnit, MathContext.DECIMAL64);
    }

    /** The customer's tier, or null when there is no customer or loyalty cannot be reached (no discount). */
    private String tierOf(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return null;
        }
        try {
            return loyalty.tier(customerId);
        } catch (RestClientException e) {
            log.warn("Loyalty tier for customer {} unavailable, pricing without discount: {}", customerId, e.getMessage());
            return null;
        }
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
