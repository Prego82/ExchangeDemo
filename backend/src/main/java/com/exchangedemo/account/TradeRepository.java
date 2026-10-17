package com.exchangedemo.account;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findByAccountIdOrderByExecutedAtDesc(Long accountId, Pageable pageable);

    List<Trade> findByAgentIdOrderByExecutedAtDesc(Long agentId, Pageable pageable);

    List<Trade> findByAgentId(Long agentId);

    @Query("select coalesce(sum(t.realizedPnl), 0) from Trade t where t.accountId = :accountId")
    BigDecimal realizedPnl(Long accountId);

    @Query("select coalesce(sum(t.fee), 0) from Trade t where t.accountId = :accountId")
    BigDecimal totalFees(Long accountId);

    void deleteByAccountId(Long accountId);
}
