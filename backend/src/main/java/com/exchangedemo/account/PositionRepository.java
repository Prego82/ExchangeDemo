package com.exchangedemo.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PositionRepository extends JpaRepository<Position, Long> {

    List<Position> findByAccountIdOrderBySymbol(Long accountId);

    Optional<Position> findByAccountIdAndSymbol(Long accountId, String symbol);

    List<Position> findByOwnerAgentId(Long ownerAgentId);

    void deleteByAccountId(Long accountId);
}
