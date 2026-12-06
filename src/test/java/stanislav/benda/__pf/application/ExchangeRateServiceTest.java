package stanislav.benda.__pf.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.dao.DataAccessResourceFailureException;
import stanislav.benda.__pf.application.exception.BankTimeoutException;
import stanislav.benda.__pf.application.exception.BankUnavailableException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import stanislav.benda.__pf.domain.ExchangeRateList;
import stanislav.benda.__pf.repository.ExchangeRateListsRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ExchangeRateServiceTest {
    private static final String BANK_URL = "https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v2/rates/exchangerates?web-api-key=test-key";
    private ExchangeRateListsRepository repository;
    private MockRestServiceServer bank;
    private ExchangeRateService service;

    @BeforeEach
    void setUp() {
        repository = mock(ExchangeRateListsRepository.class);
        RestClient.Builder builder = RestClient.builder();
        bank = MockRestServiceServer.bindTo(builder).build();
        service = new ExchangeRateService(repository, "test-key", builder.build());
    }

    @Test
    void readsDatabaseWithoutCallingBank() {
        ExchangeRateList rate = new ExchangeRateList();
        rate.setShortName("EUR");
        List<ExchangeRateList> stored = List.of(rate);
        when(repository.findAll()).thenReturn(stored);

        assertEquals(stored, service.getExchangeRateLists(true));

        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
        bank.verify();
    }

    @Test
    void returnsEmptyListWhenDatabaseIsEmpty() {
        when(repository.findAll()).thenReturn(List.of());

        assertTrue(service.getExchangeRateLists(true).isEmpty());

        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
        bank.verify();
    }

    @Test
    void fetchesDeserializesAndSavesBankRatesThenReturnsSavedEntities() {
        bank.expect(requestTo(BANK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        [{"shortName":"AUD","validFrom":"2022-04-26T00:00:00",
                          "name":"Dollar","country":"Australia","move":-0.5,"amount":1,
                          "valBuy":15.74,"valSell":16.88,"valMid":16.306,
                          "currBuy":15.898,"currSell":16.714,"currMid":16.306,
                          "version":1,"cnbMid":16.31,"ecbMid":1.497}]
                        """, MediaType.APPLICATION_JSON));
        when(repository.saveAll(anyList())).thenAnswer(invocation -> {
            List<ExchangeRateList> rates = invocation.getArgument(0);
            assertEquals(1, rates.size());
            ExchangeRateList rate = rates.get(0);
            assertNull(rate.getId());
            assertEquals("AUD", rate.getShortName());
            assertEquals(LocalDateTime.of(2022, 4, 26, 0, 0), rate.getValidFrom());
            assertEquals("Dollar", rate.getName());
            assertEquals("Australia", rate.getCountry());
            assertEquals(new BigDecimal("-0.5"), rate.getMove());
            assertEquals(1, rate.getAmount());
            assertEquals(new BigDecimal("15.74"), rate.getValBuy());
            assertEquals(new BigDecimal("16.88"), rate.getValSell());
            assertEquals(new BigDecimal("16.306"), rate.getValMid());
            assertEquals(new BigDecimal("15.898"), rate.getCurrBuy());
            assertEquals(new BigDecimal("16.714"), rate.getCurrSell());
            assertEquals(new BigDecimal("16.306"), rate.getCurrMid());
            assertEquals(1, rate.getVersion());
            assertEquals(new BigDecimal("16.31"), rate.getCnbMid());
            assertEquals(new BigDecimal("1.497"), rate.getEcbMid());
            rate.setId(42L);
            return rates;
        });

        assertEquals(42L, service.getExchangeRateLists(false).get(0).getId());

        verify(repository).lockForImport();
        verify(repository).findByShortNameInOrderByIdAsc(List.of("AUD"));
        verify(repository).saveAll(anyList());
        verifyNoMoreInteractions(repository);
        bank.verify();
    }


    @Test
    void reusesExistingRecordDespiteDifferentDecimalScale() {
        ExchangeRateList stored = new ExchangeRateList();
        stored.setId(42L);
        stored.setShortName("EUR");
        stored.setCurrMid(new BigDecimal("25.100000"));
        when(repository.findByShortNameInOrderByIdAsc(List.of("EUR"))).thenReturn(List.of(stored));
        bank.expect(requestTo(BANK_URL)).andRespond(withSuccess(
                "[{\"shortName\":\"EUR\",\"currMid\":25.1}]", MediaType.APPLICATION_JSON));

        assertEquals(List.of(stored), service.getExchangeRateLists(false));

        verify(repository, never()).saveAll(anyList());
        bank.verify();
    }

    @Test
    void deduplicatesWithinResponseAndKeepsChangedRatesAndNewDates() {
        bank.expect(requestTo(BANK_URL)).andRespond(withSuccess("""
                [{"shortName":"EUR","currMid":25.1,"validFrom":"2022-04-26T00:00:00"},
                 {"shortName":"EUR","currMid":25.100,"validFrom":"2022-04-26T00:00:00"},
                 {"shortName":"EUR","currMid":25.2,"validFrom":"2022-04-26T00:00:00"},
                 {"shortName":"EUR","currMid":25.1,"validFrom":"2022-04-27T00:00:00"}]
                """, MediaType.APPLICATION_JSON));
        when(repository.saveAll(anyList())).thenAnswer(invocation -> {
            List<ExchangeRateList> rows = invocation.getArgument(0);
            assertEquals(3, rows.size());
            for (int i = 0; i < rows.size(); i++) rows.get(i).setId((long) i + 1);
            return rows;
        });

        List<ExchangeRateList> result = service.getExchangeRateLists(false);

        assertEquals(List.of(1L, 2L, 3L), result.stream().map(ExchangeRateList::getId).toList());
        bank.verify();
    }

    @Test
    void mixedImportReturnsExistingAndNewRecordsAndIgnoresUpstreamId() {
        ExchangeRateList stored = new ExchangeRateList();
        stored.setId(42L);
        stored.setShortName("EUR");
        when(repository.findByShortNameInOrderByIdAsc(List.of("EUR", "USD"))).thenReturn(List.of(stored));
        bank.expect(requestTo(BANK_URL)).andRespond(withSuccess(
                "[{\"shortName\":\"EUR\"},{\"id\":42,\"shortName\":\"USD\"}]", MediaType.APPLICATION_JSON));
        when(repository.saveAll(anyList())).thenAnswer(invocation -> {
            List<ExchangeRateList> rows = invocation.getArgument(0);
            assertEquals(1, rows.size());
            assertEquals("USD", rows.get(0).getShortName());
            assertNull(rows.get(0).getId());
            rows.get(0).setId(43L);
            return rows;
        });

        assertEquals(List.of(42L, 43L), service.getExchangeRateLists(false).stream()
                .map(ExchangeRateList::getId).toList());
        bank.verify();
    }

    @Test
    void doesNotWriteToDatabaseWhenBankReturnsNoBody() {
        bank.expect(requestTo(BANK_URL)).andRespond(withNoContent());

        assertThrows(BankUnavailableException.class, () -> service.getExchangeRateLists(false));

        verifyNoInteractions(repository);
        bank.verify();
    }

    @Test
    void doesNotWriteToDatabaseWhenBankFails() {
        bank.expect(requestTo(BANK_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        BankUnavailableException exception = assertThrows(BankUnavailableException.class,
                () -> service.getExchangeRateLists(false));
        assertInstanceOf(RestClientResponseException.class, exception.getCause());

        verifyNoInteractions(repository);
        bank.verify();
    }
    @Test
    void wrapsNestedTimeoutWithoutWritingToDatabase() {
        SocketTimeoutException timeout = new SocketTimeoutException("Read timed out");
        IOException failure = new IOException("Connection failed", timeout);
        bank.expect(requestTo(BANK_URL)).andRespond(withException(failure));

        BankTimeoutException exception = assertThrows(BankTimeoutException.class,
                () -> service.getExchangeRateLists(false));

        assertSame(failure, exception.getCause().getCause());
        verifyNoInteractions(repository);
        bank.verify();
    }

    @Test
    void wrapsConnectionFailureWithoutWritingToDatabase() {
        IOException failure = new IOException("Connection refused");
        bank.expect(requestTo(BANK_URL)).andRespond(withException(failure));

        BankUnavailableException exception = assertThrows(BankUnavailableException.class,
                () -> service.getExchangeRateLists(false));

        assertSame(failure, exception.getCause().getCause());
        verifyNoInteractions(repository);
        bank.verify();
    }

    @Test
    void rejectsMalformedJsonWithoutWritingToDatabase() {
        bank.expect(requestTo(BANK_URL))
                .andRespond(withSuccess("[{invalid", MediaType.APPLICATION_JSON));

        assertThrows(BankUnavailableException.class, () -> service.getExchangeRateLists(false));

        verifyNoInteractions(repository);
        bank.verify();
    }

    @Test
    void acceptsEmptyArray() {
        bank.expect(requestTo(BANK_URL))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertTrue(service.getExchangeRateLists(false).isEmpty());

        verifyNoInteractions(repository);
        bank.verify();
    }

    @Test
    void doesNotWrapDatabaseFailureAsBankFailure() {
        bank.expect(requestTo(BANK_URL))
                .andRespond(withSuccess("[{\"shortName\":\"EUR\"}]", MediaType.APPLICATION_JSON));
        DataAccessResourceFailureException failure = new DataAccessResourceFailureException("DB unavailable");
        when(repository.saveAll(anyList())).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> service.getExchangeRateLists(false)));
        bank.verify();
    }
}
