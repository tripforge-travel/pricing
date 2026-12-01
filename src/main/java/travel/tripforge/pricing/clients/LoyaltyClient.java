package travel.tripforge.pricing.clients;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Locale;

/** The loyalty service's tier lookup. Tiers are cached (cache {@code tiers}). */
@Component
public class LoyaltyClient {

    /** The tier of a customer without a loyalty account. */
    public static final String NO_TIER = "NONE";

    private final RestClient http;

    public LoyaltyClient(RestClient.Builder builder, @Value("${clients.loyalty-url}") String baseUrl) {
        this.http = builder.baseUrl(baseUrl).build();
    }

    /** The customer's tier name, upper case (e.g. {@code GOLD}); {@link #NO_TIER} if they have no account. */
    @Cacheable(cacheNames = "tiers", key = "#customerId")
    public String tier(String customerId) {
        try {
            JsonNode body = http.get().uri("/tiers/{customerId}", customerId).retrieve().body(JsonNode.class);
            String tier = body == null ? null : body.path("tier").asText(null);
            return tier == null || tier.isBlank() ? NO_TIER : tier.toUpperCase(Locale.ROOT);
        } catch (HttpClientErrorException.NotFound e) {
            return NO_TIER;
        }
    }
}
