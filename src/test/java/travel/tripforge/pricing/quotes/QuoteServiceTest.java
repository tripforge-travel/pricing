package travel.tripforge.pricing.quotes;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import travel.tripforge.pricing.clients.CurrencyClient;
import travel.tripforge.pricing.clients.LoyaltyClient;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuoteServiceTest {

    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");

    private final PricingProperties properties = new PricingProperties("USD", Duration.ofMinutes(30),
            Map.of(ItemType.FLIGHT, new PricingProperties.Rule(new BigDecimal("0.12"), new BigDecimal("15")),
                    ItemType.HOTEL, new PricingProperties.Rule(new BigDecimal("0.14"), new BigDecimal("5"))),
            Map.of("GOLD", new BigDecimal("0.10")));
    private final CurrencyClient currency = mock(CurrencyClient.class);
    private final LoyaltyClient loyalty = mock(LoyaltyClient.class);
    private final QuoteStore store = mock(QuoteStore.class);
    private final QuoteService service = new QuoteService(properties, currency, loyalty, store, Clock.fixed(NOW, ZoneOffset.UTC));

    private static QuoteService.Item flight(String fare, String currency, int seats) {
        return new QuoteService.Item(ItemType.FLIGHT, "FL00001", new BigDecimal(fare), currency, seats);
    }

    @Test
    void appliesTierDiscountTaxesAndFees() {
        when(loyalty.tier("c-1")).thenReturn("GOLD");

        Quote quote = service.quote("c-1", List.of(flight("200.00", "USD", 2)));

        Quote.Line line = quote.lines().get(0);
        assertThat(line.base()).isEqualByComparingTo("400.00");
        assertThat(line.discount()).isEqualByComparingTo("40.00");
        assertThat(line.taxes()).isEqualByComparingTo("43.20");
        assertThat(line.fees()).isEqualByComparingTo("15.00");
        assertThat(line.total()).isEqualByComparingTo("418.20");
        assertThat(quote.total()).isEqualByComparingTo("418.20");
        assertThat(quote.tier()).isEqualTo("GOLD");
        assertThat(quote.currency()).isEqualTo("USD");
        verify(currency, never()).rates(anyString());
    }

    @Test
    void convertsFaresSetInAnotherCurrency() {
        when(currency.rates("USD")).thenReturn(new CurrencyClient.Rates("USD",
                new HashMap<>(Map.of("USD", BigDecimal.ONE, "GBP", new BigDecimal("0.79")))));

        Quote quote = service.quote(null, List.of(flight("79.00", "gbp", 1)));

        Quote.Line line = quote.lines().get(0);
        assertThat(line.fareCurrency()).isEqualTo("GBP");
        assertThat(line.unitPrice()).isEqualByComparingTo("100.00");
        assertThat(line.total()).isEqualByComparingTo("127.00");
    }

    @Test
    void quotesInTheRequestedCurrencyConvertingFaresAndFees() {
        when(currency.rates("GBP")).thenReturn(new CurrencyClient.Rates("GBP",
                new HashMap<>(Map.of("GBP", BigDecimal.ONE, "USD", new BigDecimal("1.25")))));

        Quote quote = service.quote(null, "gbp", List.of(flight("100.00", "USD", 1), flight("80.00", "GBP", 1)));

        assertThat(quote.currency()).isEqualTo("GBP");
        Quote.Line usd = quote.lines().get(0);
        assertThat(usd.unitPrice()).isEqualByComparingTo("80.00");   // 100 USD / 1.25
        assertThat(usd.fees()).isEqualByComparingTo("12.00");        // 15 USD fee / 1.25
        assertThat(usd.total()).isEqualByComparingTo("101.60");      // 80 + 9.60 tax + 12 fee
        assertThat(quote.lines().get(1).unitPrice()).isEqualByComparingTo("80.00");
    }

    @Test
    void anonymousQuotesHaveNoDiscountAndDoNotCallLoyalty() {
        Quote quote = service.quote(null, List.of(flight("100.00", "USD", 1)));

        assertThat(quote.tier()).isNull();
        assertThat(quote.lines().get(0).discount()).isEqualByComparingTo("0");
        verify(loyalty, never()).tier(anyString());
    }

    @Test
    void pricesWithoutDiscountWhenLoyaltyIsDown() {
        when(loyalty.tier("c-1")).thenThrow(new ResourceAccessException("connect timed out"));

        Quote quote = service.quote("c-1", List.of(flight("100.00", "USD", 1)));

        assertThat(quote.tier()).isNull();
        assertThat(quote.total()).isEqualByComparingTo("127.00");
    }

    @Test
    void pricesManyItemsOfDifferentTypes() {
        when(loyalty.tier("c-1")).thenReturn("NONE");
        QuoteService.Item hotel = new QuoteService.Item(ItemType.HOTEL, "HT00001", new BigDecimal("150.00"), "USD", 7);

        Quote quote = service.quote("c-1", List.of(flight("300.00", "USD", 1), hotel));

        assertThat(quote.lines()).hasSize(2);
        assertThat(quote.lines().get(1).total()).isEqualByComparingTo("1202.00"); // 1050 + 147 tax + 5 fee
        assertThat(quote.total()).isEqualByComparingTo("1553.00");                 // 351 + 1202
    }

    @Test
    void unsupportedFareCurrencyIsRejected() {
        when(currency.rates("USD")).thenReturn(new CurrencyClient.Rates("USD", new HashMap<>(Map.of("USD", BigDecimal.ONE))));

        assertThatThrownBy(() -> service.quote(null, List.of(flight("10", "XYZ", 1))))
                .isInstanceOf(QuoteService.UnsupportedCurrency.class);
    }

    @Test
    void savesTheQuoteForItsTtl() {
        Quote quote = service.quote(null, List.of(flight("100.00", "USD", 1)));

        assertThat(quote.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        verify(store).save(quote, Duration.ofMinutes(30));
    }

    @Test
    void itemTypeWithoutARuleHasNoTaxOrFee() {
        Quote quote = service.quote(null, List.of(new QuoteService.Item(ItemType.CAR, "CR00001", new BigDecimal("40"), "USD", 3)));

        assertThat(quote.total()).isEqualByComparingTo("120.00");
        verify(store).save(any(), any());
    }
}
