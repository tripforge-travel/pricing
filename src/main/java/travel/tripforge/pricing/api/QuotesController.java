package travel.tripforge.pricing.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import travel.tripforge.pricing.quotes.ItemType;
import travel.tripforge.pricing.quotes.Quote;
import travel.tripforge.pricing.quotes.QuoteService;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/quotes")
public class QuotesController {

    private final QuoteService quotes;

    public QuotesController(QuoteService quotes) {
        this.quotes = quotes;
    }

    /** {@code currency}: the currency to quote in (optional; default {@code pricing.currency}). */
    public record QuoteRequest(String customerId, @Pattern(regexp = "[A-Za-z]{3}") String currency,
                               @NotEmpty @Size(max = 500) List<@Valid @NotNull ItemIn> items) {
    }

    /**
     * @param fare     base fare per unit in {@code currency}
     * @param units    seats (flight), room-nights (hotel) or car-days (car); defaults to 1
     */
    public record ItemIn(
            @NotNull ItemType type,
            @NotBlank String itemId,
            @NotNull @PositiveOrZero BigDecimal fare,
            @NotNull @Pattern(regexp = "[A-Za-z]{3}") String currency,
            @Min(1) @Max(1000) Integer units) {
    }

    /** Prices one or many items for a customer (customerId optional: no loyalty discount without it). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Quote create(@Valid @RequestBody QuoteRequest request) {
        List<QuoteService.Item> items = request.items().stream()
                .map(i -> new QuoteService.Item(i.type(), i.itemId(), i.fare(), i.currency(), i.units() == null ? 1 : i.units()))
                .toList();
        return quotes.quote(request.customerId(), request.currency(), items);
    }

    @GetMapping("/{id}")
    public Quote get(@PathVariable UUID id) {
        return quotes.find(id).orElseThrow(() -> new QuoteNotFound(id));
    }

    static class QuoteNotFound extends RuntimeException {
        QuoteNotFound(UUID id) {
            super("Quote " + id + " not found or expired");
        }
    }
}
