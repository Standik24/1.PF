package stanislav.benda.__pf.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;
import stanislav.benda.__pf.application.exception.BankTimeoutException;
import stanislav.benda.__pf.application.exception.BankUnavailableException;
import stanislav.benda.__pf.domain.ExchangeRateList;
import stanislav.benda.__pf.repository.ExchangeRateListsRepository;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.math.BigDecimal;
import java.util.stream.Stream;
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

    @Transactional
    public List<ExchangeRateList> getExchangeRateLists(boolean useDb) {
        if (useDb) {
            return exchangeRateRepository.findAll();
        }

        ExchangeRateList[] rates = fetchBankRates();
        if (rates.length == 0) {
            return List.of();
        }

        exchangeRateRepository.lockForImport();
        List<String> currencies = Stream.of(rates).map(ExchangeRateList::getShortName).distinct().toList();
        Map<List<Object>, ExchangeRateList> stored = new LinkedHashMap<>();
        for (ExchangeRateList rate : exchangeRateRepository.findByShortNameInOrderByIdAsc(currencies)) {
            stored.putIfAbsent(contentOf(rate), rate);
        }

        Map<List<Object>, ExchangeRateList> incoming = new LinkedHashMap<>();
        for (ExchangeRateList rate : rates) {
            incoming.putIfAbsent(contentOf(rate), rate);
        }
        List<ExchangeRateList> newRates = new ArrayList<>();
        incoming.forEach((content, rate) -> {
            if (!stored.containsKey(content)) {
                rate.setId(null);
                newRates.add(rate);
            }
        });
        if (!newRates.isEmpty()) {
            for (ExchangeRateList saved : exchangeRateRepository.saveAll(newRates)) {
                stored.put(contentOf(saved), saved);
            }
        }
        return incoming.keySet().stream().map(stored::get).toList();
    }

    private List<Object> contentOf(ExchangeRateList rate) {
        return Stream.<Object>of(rate.getShortName(), rate.getValidFrom(), rate.getName(),
                        rate.getCountry(), rate.getMove(), rate.getAmount(), rate.getValBuy(),
                        rate.getValSell(), rate.getValMid(), rate.getCurrBuy(), rate.getCurrSell(),
                        rate.getCurrMid(), rate.getVersion(), rate.getCnbMid(), rate.getEcbMid())
                .map(value -> value instanceof BigDecimal decimal ? decimal.stripTrailingZeros() : value)
                .toList();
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
