package travel.tripforge.pricing.clients;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** The currency service. Rates are cached (cache {@code rates}, spring.cache.redis.time-to-live). */
@Component
public class CurrencyClient {

    private final RestClient http;

    public CurrencyClient(RestClient.Builder builder, @Value("${clients.currency-url}") String baseUrl) {
        this.http = builder.baseUrl(baseUrl).build();
    }

    /** Units of each currency per one unit of {@code base}. */
    public record Rates(String base, HashMap<String, BigDecimal> rates) implements Serializable {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RatesResponse(String base, Map<String, BigDecimal> rates) {
    }

    @Cacheable(cacheNames = "rates", key = "#base")
    public Rates rates(String base) {
        RatesResponse body = http.get().uri("/rates?base={base}", base).retrieve().body(RatesResponse.class);
        if (body == null || body.rates() == null) {
            throw new IllegalStateException("currency returned no rates for " + base);
        }
        return new Rates(body.base(), new HashMap<>(body.rates()));
    }
}
