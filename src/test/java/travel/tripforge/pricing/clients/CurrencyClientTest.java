package travel.tripforge.pricing.clients;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(value = CurrencyClient.class, properties = "clients.currency-url=http://currency.test")
class CurrencyClientTest {

    @Autowired
    CurrencyClient client;
    @Autowired
    MockRestServiceServer server;

    @Test
    void readsRatesForABase() {
        server.expect(requestTo("http://currency.test/rates?base=USD"))
                .andRespond(withSuccess("""
                        {"base":"USD","rates":{"USD":1,"GBP":0.79},"updatedAt":"2027-03-01T10:00:00Z"}""",
                        MediaType.APPLICATION_JSON));

        CurrencyClient.Rates rates = client.rates("USD");

        assertThat(rates.base()).isEqualTo("USD");
        assertThat(rates.rates().get("GBP")).isEqualByComparingTo("0.79");
        server.verify();
    }
}
