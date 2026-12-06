package stanislav.benda.__pf.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import stanislav.benda.__pf.domain.ExchangeRateList;

public interface ExchangeRateListsRepository extends JpaRepository<ExchangeRateList, Long> {
    List<ExchangeRateList> findByShortNameInOrderByIdAsc(List<String> shortNames);

    @Modifying
    @Query(value = "LOCK TABLE exchange_rate_list IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void lockForImport();
}
