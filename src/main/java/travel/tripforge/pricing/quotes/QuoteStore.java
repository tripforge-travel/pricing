package travel.tripforge.pricing.quotes;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Quotes in Redis under {@code pricing:quote:<id>}, kept for {@code pricing.quote-ttl}. */
@Component
public class QuoteStore {

    static final String PREFIX = "pricing:quote:";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public QuoteStore(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public void save(Quote quote, Duration ttl) {
        try {
            redis.opsForValue().set(PREFIX + quote.id(), mapper.writeValueAsString(quote), ttl);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise quote", e);
        }
    }

    public Optional<Quote> find(UUID id) {
        String json = redis.opsForValue().get(PREFIX + id);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(json, Quote.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unreadable quote " + id, e);
        }
    }
}
