package travel.tripforge.pricing.clients;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(value = LoyaltyClient.class, properties = "clients.loyalty-url=http://loyalty.test")
class LoyaltyClientTest {

    @Autowired
    LoyaltyClient client;
    @Autowired
    MockRestServiceServer server;

    @Test
    void readsTheCustomersTier() {
        server.expect(requestTo("http://loyalty.test/tiers/c-1"))
                .andRespond(withSuccess("{\"customerId\":\"c-1\",\"tier\":\"gold\"}", MediaType.APPLICATION_JSON));

        assertThat(client.tier("c-1")).isEqualTo("GOLD");
    }

    @Test
    void readsLoyaltysTierViewShape() {
        server.expect(requestTo("http://loyalty.test/tiers/cust-000001")).andRespond(withSuccess(
                "{\"customerId\":\"cust-000001\",\"tier\":\"BLUE\",\"discountPercent\":0}", MediaType.APPLICATION_JSON));

        assertThat(client.tier("cust-000001")).isEqualTo("BLUE");
    }

    @Test
    void customerWithoutAnAccountHasNoTier() {
        server.expect(requestTo("http://loyalty.test/tiers/c-2")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.tier("c-2")).isEqualTo(LoyaltyClient.NO_TIER);
    }
}
