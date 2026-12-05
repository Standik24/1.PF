package stanislav.benda.__pf.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import stanislav.benda.__pf.domain.ExchangeRateList;
import stanislav.benda.__pf.repository.ExchangeRateListsRepository;

import java.util.List;

@Service
public class ExchangeRateService {
    private final ExchangeRateListsRepository exchangeRateRepository;

    private final RestClient bankClient;
    private final String apiKey;

    @Autowired
    public ExchangeRateService(ExchangeRateListsRepository exchangeRateRepository,
                               @Value("${csas.api-key}") String apiKey) {
        this(exchangeRateRepository, apiKey, RestClient.create());
    }

    ExchangeRateService(ExchangeRateListsRepository exchangeRateRepository,
                        String apiKey, RestClient bankClient) {
        this.apiKey = apiKey;
        this.exchangeRateRepository = exchangeRateRepository;
        this.bankClient = bankClient;
    }

    public List<ExchangeRateList> getExchangeRateLists(boolean useDb) {
        if (useDb) {
            return exchangeRateRepository.findAll();
        }

        ExchangeRateList[] rates = bankClient.get()
                .uri("https://webapi.developers.erstegroup.com/api/csas/public/sandbox/v2/rates/exchangerates?web-api-key={key}", apiKey)
                .retrieve()
                .body(ExchangeRateList[].class);

        if (rates == null) {
            throw new IllegalStateException("Bank returned an empty response body");
        }
        return exchangeRateRepository.saveAll(List.of(rates));
    }
}
