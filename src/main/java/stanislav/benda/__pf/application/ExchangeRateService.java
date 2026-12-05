package stanislav.benda.__pf.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;
import stanislav.benda.__pf.application.exception.BankTimeoutException;
import stanislav.benda.__pf.application.exception.BankUnavailableException;
import stanislav.benda.__pf.domain.ExchangeRateList;
import stanislav.benda.__pf.repository.ExchangeRateListsRepository;

import java.util.List;
import java.net.SocketTimeoutException;

@Service
public class ExchangeRateService {
    private static final String BANK_URL = "https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v2/rates/exchangerates?web-api-key={key}";
    private final ExchangeRateListsRepository exchangeRateRepository;

    private final RestClient bankClient;
    private final String apiKey;

    public ExchangeRateService(ExchangeRateListsRepository exchangeRateRepository,
                               @Value("${csas.api-key}") String apiKey,
                               @Qualifier("bankClient") RestClient bankClient) {
        this.apiKey = apiKey;
        this.exchangeRateRepository = exchangeRateRepository;
        this.bankClient = bankClient;
    }

    public List<ExchangeRateList> getExchangeRateLists(boolean useDb) {
        if (useDb) {
            return exchangeRateRepository.findAll();
        }

        ExchangeRateList[] rates = fetchBankRates();
        return exchangeRateRepository.saveAll(List.of(rates));
    }

    private ExchangeRateList[] fetchBankRates() {
        try {
            ExchangeRateList[] rates = bankClient.get()
                    .uri(BANK_URL, apiKey)
                    .retrieve()
                    .body(ExchangeRateList[].class);

            if (rates == null) {
                throw new BankUnavailableException("Bank returned an empty response body", null);
            }
            return rates;
        } catch (ResourceAccessException ex) {
            if (hasTimeoutCause(ex)) {
                throw new BankTimeoutException("Bank request timed out", ex);
            }
            throw new BankUnavailableException("Bank connection failed", ex);
        } catch (RestClientException ex) {
            throw new BankUnavailableException("Bank response failed", ex);
        }
    }

    private boolean hasTimeoutCause(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
