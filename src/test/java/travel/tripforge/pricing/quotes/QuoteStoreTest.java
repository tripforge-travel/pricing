package travel.tripforge.pricing.quotes;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuoteStoreTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void savesWithTtlAndReadsBack() {
        when(redis.opsForValue()).thenReturn(values);
        QuoteStore store = new QuoteStore(redis, mapper);
        Instant now = Instant.parse("2027-03-01T10:00:00Z");
        Quote quote = new Quote(UUID.randomUUID(), "c-1", "USD", "GOLD",
                List.of(new Quote.Line(ItemType.HOTEL, "HT00001", 7, new BigDecimal("150.00"), "USD",
                        new BigDecimal("150.00"), new BigDecimal("1050.00"), new BigDecimal("0.00"),
                        new BigDecimal("147.00"), new BigDecimal("5.00"), new BigDecimal("1202.00"))),
                new BigDecimal("1202.00"), now, now.plusSeconds(1800));

        store.save(quote, Duration.ofMinutes(30));
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq("pricing:quote:" + quote.id()), json.capture(), eq(Duration.ofMinutes(30)));
        when(values.get("pricing:quote:" + quote.id())).thenReturn(json.getValue());

        assertThat(store.find(quote.id())).contains(quote);
        assertThat(store.find(UUID.randomUUID())).isEmpty();
    }
}
