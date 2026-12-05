package stanislav.benda.__pf.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import stanislav.benda.__pf.application.ExchangeRateService;
import stanislav.benda.__pf.domain.ExchangeRateList;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ExchangeRateListsControllerTest {
    private ExchangeRateService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ExchangeRateService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ExchangeRateListsController(service)).build();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void passesUsedbToServiceAndReturnsJson(boolean useDb) throws Exception {
        ExchangeRateList rate = new ExchangeRateList();
        rate.setId(1L);
        rate.setShortName("EUR");
        rate.setCurrMid(new BigDecimal("25.125"));
        when(service.getExchangeRateLists(useDb)).thenReturn(List.of(rate));

        mvc.perform(get("/api/v1/exchange-rates").param("usedb", Boolean.toString(useDb)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].shortName").value("EUR"))
                .andExpect(jsonPath("$[0].currMid").value(25.125));

        verify(service).getExchangeRateLists(useDb);
        verifyNoMoreInteractions(service);
    }

    @Test
    void rejectsMissingUsedb() throws Exception {
        mvc.perform(get("/api/v1/exchange-rates"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidUsedb() throws Exception {
        mvc.perform(get("/api/v1/exchange-rates").param("usedb", "invalid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
