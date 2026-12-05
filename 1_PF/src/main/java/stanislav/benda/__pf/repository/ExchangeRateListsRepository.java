package stanislav.benda.__pf.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import stanislav.benda.__pf.domain.ExchangeRateList;

public interface ExchangeRateListsRepository extends JpaRepository<ExchangeRateList, Long> {
}
