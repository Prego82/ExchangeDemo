package com.exchangedemo.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal cash;

    @Column(nullable = false, precision = 24, scale = 8)
    private BigDecimal initialCash;

    @Column(nullable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected Account() {
    }

    public Account(String name, String currency, BigDecimal initialCash) {
        this.name = name;
        this.currency = currency;
        this.cash = initialCash;
        this.initialCash = initialCash;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCurrency() { return currency; }
    public BigDecimal getCash() { return cash; }
    public BigDecimal getInitialCash() { return initialCash; }
    public Instant getCreatedAt() { return createdAt; }

    public void setCash(BigDecimal cash) { this.cash = cash; }
}
