package stanislav.benda.__pf.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
public class ExchangeRateList {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(nullable = false)
    private Long id;

    private String shortName;
    private LocalDateTime validFrom;
    private String name;
    private String country;
    @Column(precision = 12, scale = 6)
    private BigDecimal move;
    private Integer amount;
    @Column(precision = 12, scale = 6)
    private BigDecimal valBuy;
    @Column(precision = 12, scale = 6)
    private BigDecimal valSell;
    @Column(precision = 12, scale = 6)
    private BigDecimal valMid;
    @Column(precision = 12, scale = 6)
    private BigDecimal currBuy;
    @Column(precision = 12, scale = 6)
    private BigDecimal currSell;
    @Column(precision = 12, scale = 6)
    private BigDecimal currMid;
    private Integer version;
    @Column(precision = 12, scale = 6)
    private BigDecimal cnbMid;
    @Column(precision = 12, scale = 6)
    private BigDecimal ecbMid;
}
