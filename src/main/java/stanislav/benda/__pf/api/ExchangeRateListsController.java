package stanislav.benda.__pf.api;


import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import stanislav.benda.__pf.application.ExchangeRateService;
import stanislav.benda.__pf.domain.ExchangeRateList;

import java.util.List;

@RestController
@RequestMapping("/api/v1/exchange-rates")
@RequiredArgsConstructor
public class ExchangeRateListsController {
    private final ExchangeRateService exchangeRateService;

    @GetMapping
    public List<ExchangeRateList> getExchangeRateLists(@RequestParam("usedb") boolean useDb) {
        return exchangeRateService.getExchangeRateLists(useDb);
    }
}
