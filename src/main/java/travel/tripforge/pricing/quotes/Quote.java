package travel.tripforge.pricing.quotes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A price for one or many items, for one customer, in {@code currency}.
 *
 * @param tier the customer's loyalty tier used for discounts; null if not known
 */
public record Quote(
        UUID id,
        String customerId,
        String currency,
        String tier,
        List<Line> lines,
        BigDecimal total,
        Instant createdAt,
        Instant expiresAt) {

    /**
     * @param fare         the item's base fare per unit, as given, in {@code fareCurrency}
     * @param unitPrice    the fare per unit in the quote currency
     * @param base         unitPrice × units
     * @param discount     the loyalty tier discount on the base
     * @param taxes        taxes on base − discount
     * @param fees         the flat service fee
     * @param total        base − discount + taxes + fees
     */
    public record Line(
            ItemType type,
            String itemId,
            int units,
            BigDecimal fare,
            String fareCurrency,
            BigDecimal unitPrice,
            BigDecimal base,
            BigDecimal discount,
            BigDecimal taxes,
            BigDecimal fees,
            BigDecimal total) {
    }
}
