package stanislav.benda.__pf.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import stanislav.benda.__pf.domain.ExchangeRateList;
import stanislav.benda.__pf.repository.ExchangeRateListsRepository;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// Requires a dedicated disposable database; never point this test at application data.
@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_TESTS", matches = "true")
@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_DATABASE_URL:jdbc:postgresql://localhost:55432/exchange_rates_test}",
        "spring.datasource.username=exchange_test",
        "spring.datasource.password=exchange_test",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import(ExchangeRateImportDatabaseTest.BankStub.class)
class ExchangeRateImportDatabaseTest {
    @Autowired private ExchangeRateService service;
    @Autowired private ExchangeRateListsRepository repository;

    @BeforeEach
    void clearTestDatabase() {
        repository.deleteAll();
    }

    @Test
    void repeatedImportReusesIdsAfterDatabaseDecimalConversion() {
        assertTrue(service.getExchangeRateLists(true).isEmpty());
        List<Long> first = ids(service.getExchangeRateLists(false));

        assertEquals(2, first.size());
        assertEquals(first, ids(service.getExchangeRateLists(false)));
        assertEquals(2, repository.count());
        assertEquals(2, service.getExchangeRateLists(true).size());
    }

    @Test
    void concurrentImportsReturnSameIdsWithoutDuplicates() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return ids(service.getExchangeRateLists(false));
            });
            var second = executor.submit(() -> {
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return ids(service.getExchangeRateLists(false));
            });
            start.countDown();

            assertEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(2, repository.count());
        }
    }

    private List<Long> ids(List<ExchangeRateList> rows) {
        return rows.stream().map(ExchangeRateList::getId).toList();
    }

    @TestConfiguration
    static class BankStub {
        @Bean
        @Primary
        @Qualifier("bankClient")
        RestClient testBankClient() {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            server.expect(manyTimes(), anything()).andRespond(withSuccess("""
                    [{"shortName":"EUR","validFrom":"2022-04-26T00:00:00","currMid":25.1},
                     {"shortName":"EUR","validFrom":"2022-04-26T00:00:00","currMid":25.100},
                     {"shortName":"USD","validFrom":"2022-04-26T00:00:00","currMid":22.798}]
                    """, MediaType.APPLICATION_JSON));
            return builder.build();
        }
    }
}
