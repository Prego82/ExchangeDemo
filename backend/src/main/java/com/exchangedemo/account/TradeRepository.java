package com.exchangedemo.account;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findByAccountIdOrderByExecutedAtDesc(Long accountId, Pageable pageable);

    List<Trade> findByAgentIdOrderByExecutedAtDesc(Long agentId, Pageable pageable);

    List<Trade> findByAgentId(Long agentId);

    @Query("select sum(t.realizedPnl) from Trade t where t.accountId = :accountId")
    BigDecimal sumRealizedPnl(@Param("accountId") Long accountId);

    @Query("select sum(t.fee) from Trade t where t.accountId = :accountId")
    BigDecimal sumFees(@Param("accountId") Long accountId);

    /** Realised P&L of the account; zero when there are no closed trades. */
    default BigDecimal realizedPnl(Long accountId) {
        BigDecimal v = sumRealizedPnl(accountId);
        return v == null ? BigDecimal.ZERO : v;
    }

    /** Commissions paid by the account; zero when there are no trades. */
    default BigDecimal totalFees(Long accountId) {
        BigDecimal v = sumFees(accountId);
        return v == null ? BigDecimal.ZERO : v;
    }

    void deleteByAccountId(Long accountId);
}
