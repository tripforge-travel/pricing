package travel.tripforge.pricing.api;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;
import travel.tripforge.pricing.quotes.ItemType;
import travel.tripforge.pricing.quotes.Quote;
import travel.tripforge.pricing.quotes.QuoteService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(QuotesController.class)
class QuotesControllerTest {

    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");
    private static final String BODY = """
            {"customerId":"c-1","items":[{"type":"flight","itemId":"FL00001","fare":200.00,"currency":"USD","units":2}]}""";

    @Autowired
    MockMvc mvc;
    @MockBean
    QuoteService quotes;

    private static Quote quote() {
        Quote.Line line = new Quote.Line(ItemType.FLIGHT, "FL00001", 2, new BigDecimal("200.00"), "USD",
                new BigDecimal("200.00"), new BigDecimal("400.00"), new BigDecimal("40.00"),
                new BigDecimal("43.20"), new BigDecimal("15.00"), new BigDecimal("418.20"));
        return new Quote(UUID.fromString("7d1f9a52-1c3e-4b8e-9d5f-0a6b2c4e8f10"), "c-1", "USD", "GOLD",
                List.of(line), new BigDecimal("418.20"), NOW, NOW.plusSeconds(1800));
    }

    @Test
    void createsAQuote() throws Exception {
        when(quotes.quote(eq("c-1"), isNull(), anyList())).thenReturn(quote());

        mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("7d1f9a52-1c3e-4b8e-9d5f-0a6b2c4e8f10"))
                .andExpect(jsonPath("$.total").value(418.20))
                .andExpect(jsonPath("$.lines[0].type").value("FLIGHT"))
                .andExpect(jsonPath("$.lines[0].discount").value(40.00));
    }

    @Test
    void quotesInTheRequestedCurrency() throws Exception {
        when(quotes.quote(eq("cust-000001"), eq("GBP"), anyList())).thenReturn(quote());

        mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"customerId":"cust-000001","currency":"GBP",
                         "items":[{"type":"HOTEL","itemId":"HT00001","fare":150.00,"currency":"USD","units":7}]}"""))
                .andExpect(status().isCreated());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<QuoteService.Item>> items = ArgumentCaptor.forClass(List.class);
        verify(quotes).quote(eq("cust-000001"), eq("GBP"), items.capture());
        assertThat(items.getValue()).containsExactly(
                new QuoteService.Item(ItemType.HOTEL, "HT00001", new BigDecimal("150.00"), "USD", 7));
    }

    @Test
    void rejectsAQuoteWithoutItems() throws Exception {
        mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"type\":\"BOAT\",\"itemId\":\"x\",\"fare\":1,\"currency\":\"USD\"}]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(quotes);
    }

    @Test
    void readsAQuoteBack() throws Exception {
        Quote quote = quote();
        when(quotes.find(quote.id())).thenReturn(Optional.of(quote));

        mvc.perform(get("/quotes/{id}", quote.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("GOLD"));
    }

    @Test
    void expiredQuoteIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(quotes.find(id)).thenReturn(Optional.empty());

        mvc.perform(get("/quotes/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void unsupportedCurrencyIsUnprocessable() throws Exception {
        when(quotes.quote(any(), any(), anyList())).thenThrow(new QuoteService.UnsupportedCurrency("XYZ"));

        mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void currencyDownIsABadGateway() throws Exception {
        when(quotes.quote(any(), any(), anyList())).thenThrow(new ResourceAccessException("connection refused"));

        mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadGateway());
    }
}
