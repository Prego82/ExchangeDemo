package com.exchangedemo.account;

import com.exchangedemo.account.Dtos.AccountResetEvent;
import com.exchangedemo.account.Dtos.AccountSummary;
import com.exchangedemo.account.Dtos.OrderRequest;
import com.exchangedemo.account.Dtos.PortfolioView;
import com.exchangedemo.account.Dtos.PositionView;
import com.exchangedemo.account.Dtos.TradeExecutedEvent;
import com.exchangedemo.account.Dtos.TradeView;
import com.exchangedemo.market.Instrument;
import com.exchangedemo.market.InstrumentCatalog;
import com.exchangedemo.market.MarketDataService;
import com.exchangedemo.market.Quote;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Demo brokerage account: market orders filled at the current bid/ask with an asset-class commission.
 * Long-only (no short selling, no leverage). Orders for one account are serialised by a per-account lock held
 * across the whole transaction, so concurrent agents and the UI cannot overdraw cash.
 */
@Service
public class AccountService implements TradingGateway {

    private static final int SCALE = 8;
    private static final BigDecimal TEN_THOUSAND = BigDecimal.valueOf(10_000);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final AccountRepository accounts;
    private final PositionRepository positions;
    private final TradeRepository trades;
    private final MarketDataService market;
    private final InstrumentCatalog catalog;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    public AccountService(AccountRepository accounts, PositionRepository positions, TradeRepository trades,
                          MarketDataService market, InstrumentCatalog catalog, ApplicationEventPublisher events,
                          TransactionTemplate tx) {
        this.accounts = accounts;
        this.positions = positions;
        this.trades = trades;
        this.market = market;
        this.catalog = catalog;
        this.events = events;
        this.tx = tx;
    }

    // ------------------------------------------------------------------ orders

    @Override
    public TradeView placeOrder(long accountId, OrderRequest order) {
        TradeView result;
        synchronized (locks.computeIfAbsent(accountId, k -> new Object())) {
            result = tx.execute(status -> execute(accountId, order));
        }
        events.publishEvent(new TradeExecutedEvent(result));
        return result;
    }

    private TradeView execute(long accountId, OrderRequest order) {
        if (order.side() == null) {
            throw new IllegalArgumentException("Order side is required");
        }
        Instrument instrument = catalog.require(order.symbol());
        Quote quote = market.requireQuote(instrument.symbol());
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown account " + accountId));

        BigDecimal price = bd(order.side() == Side.BUY ? quote.ask() : quote.bid());
        BigDecimal quantity = resolveQuantity(order, price);
        Optional<Position> existing = positions.findByAccountIdAndSymbol(accountId, instrument.symbol());

        if (order.side() == Side.SELL && existing.isPresent()
                && quantity.compareTo(existing.get().getQuantity()) > 0
                && quantity.subtract(existing.get().getQuantity()).compareTo(new BigDecimal("0.000001")) <= 0) {
            quantity = existing.get().getQuantity(); // rounding dust: close the whole position
        }

        BigDecimal notional = quantity.multiply(price).setScale(SCALE, RoundingMode.HALF_EVEN);
        BigDecimal fee = notional.multiply(BigDecimal.valueOf(instrument.assetClass().feeBps()))
                .divide(TEN_THOUSAND, SCALE, RoundingMode.HALF_EVEN);
        BigDecimal realized = null;

        if (order.side() == Side.BUY) {
            BigDecimal total = notional.add(fee);
            if (total.compareTo(account.getCash()) > 0) {
                throw new IllegalStateException("Insufficient cash: order needs %s, available %s"
                        .formatted(total.setScale(2, RoundingMode.HALF_UP), account.getCash().setScale(2, RoundingMode.HALF_UP)));
            }
            account.setCash(account.getCash().subtract(total));
            if (existing.isPresent()) {
                Position p = existing.get();
                if (order.agentId() != null && p.getOwnerAgentId() != null && !order.agentId().equals(p.getOwnerAgentId())) {
                    throw new IllegalStateException(instrument.symbol() + " position is managed by another agent");
                }
                BigDecimal newQty = p.getQuantity().add(quantity);
                BigDecimal cost = p.getQuantity().multiply(p.getAveragePrice()).add(total);
                p.setAveragePrice(cost.divide(newQty, SCALE, RoundingMode.HALF_EVEN));
                p.setQuantity(newQty);
            } else {
                // Average price is the cost basis including the opening fee.
                positions.save(new Position(accountId, instrument.symbol(), quantity,
                        total.divide(quantity, SCALE, RoundingMode.HALF_EVEN), order.agentId()));
            }
        } else {
            Position p = existing.orElseThrow(() ->
                    new IllegalStateException("No open position in " + instrument.symbol() + " (short selling is not supported)"));
            if (quantity.compareTo(p.getQuantity()) > 0) {
                throw new IllegalStateException("Cannot sell %s %s, position is %s"
                        .formatted(quantity.stripTrailingZeros().toPlainString(), instrument.symbol(),
                                p.getQuantity().stripTrailingZeros().toPlainString()));
            }
            BigDecimal proceeds = notional.subtract(fee);
            account.setCash(account.getCash().add(proceeds));
            realized = proceeds.subtract(quantity.multiply(p.getAveragePrice())).setScale(SCALE, RoundingMode.HALF_EVEN);
            BigDecimal remaining = p.getQuantity().subtract(quantity);
            if (remaining.signum() == 0) {
                positions.delete(p);
            } else {
                p.setQuantity(remaining);
            }
        }

        Trade trade = trades.save(new Trade(accountId, instrument.symbol(), order.side(), quantity, price, notional,
                fee, realized, order.agentId(), order.agentName(), truncate(order.reason(), 500)));
        return TradeView.of(trade);
    }

    private static BigDecimal resolveQuantity(OrderRequest order, BigDecimal price) {
        BigDecimal qty;
        if (order.quantity() != null && order.quantity().signum() > 0) {
            qty = order.quantity().setScale(SCALE, RoundingMode.DOWN);
        } else if (order.notional() != null && order.notional().signum() > 0) {
            qty = order.notional().divide(price, SCALE, RoundingMode.DOWN);
        } else {
            throw new IllegalArgumentException("Either a positive quantity or a positive notional amount is required");
        }
        if (qty.signum() <= 0) {
            throw new IllegalArgumentException("Order quantity rounds to zero");
        }
        return qty;
    }

    // ------------------------------------------------------------------ queries

    @Override
    @Transactional(readOnly = true)
    public PortfolioView portfolio(long accountId) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown account " + accountId));
        List<PositionView> views = new ArrayList<>();
        BigDecimal positionsValue = BigDecimal.ZERO;
        BigDecimal unrealized = BigDecimal.ZERO;
        for (Position p : positions.findByAccountIdOrderBySymbol(accountId)) {
            Instrument i = catalog.require(p.getSymbol());
            Quote q = market.requireQuote(p.getSymbol());
            BigDecimal last = bd(q.bid()); // positions are valued at the price they could be sold at
            BigDecimal value = p.getQuantity().multiply(last).setScale(SCALE, RoundingMode.HALF_EVEN);
            BigDecimal cost = p.getQuantity().multiply(p.getAveragePrice()).setScale(SCALE, RoundingMode.HALF_EVEN);
            BigDecimal pnl = value.subtract(cost);
            BigDecimal pnlPct = cost.signum() == 0 ? BigDecimal.ZERO
                    : pnl.multiply(HUNDRED).divide(cost, 4, RoundingMode.HALF_EVEN);
            views.add(new PositionView(p.getSymbol(), i.name(), i.assetClass(), p.getQuantity(), p.getAveragePrice(),
                    last, cost, value, pnl, pnlPct, p.getOwnerAgentId(), p.getOpenedAt()));
            positionsValue = positionsValue.add(value);
            unrealized = unrealized.add(pnl);
        }
        BigDecimal equity = account.getCash().add(positionsValue);
        BigDecimal totalPnl = equity.subtract(account.getInitialCash());
        BigDecimal totalPct = account.getInitialCash().signum() == 0 ? BigDecimal.ZERO
                : totalPnl.multiply(HUNDRED).divide(account.getInitialCash(), 4, RoundingMode.HALF_EVEN);
        return new PortfolioView(account.getId(), account.getName(), account.getCurrency(), account.getCash(),
                positionsValue, equity, account.getInitialCash(), trades.realizedPnl(accountId), unrealized,
                totalPnl, totalPct, trades.totalFees(accountId), views, Instant.now());
    }

    @Transactional(readOnly = true)
    public List<AccountSummary> accounts() {
        return accounts.findAll().stream()
                .map(a -> new AccountSummary(a.getId(), a.getName(), a.getCurrency(), a.getCash(), a.getInitialCash(), a.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TradeView> trades(long accountId, int limit) {
        return trades.findByAccountIdOrderByExecutedAtDesc(accountId, PageRequest.of(0, Math.min(Math.max(limit, 1), 1000)))
                .stream().map(TradeView::of).toList();
    }

    @Transactional(readOnly = true)
    public Optional<Position> position(long accountId, String symbol) {
        return positions.findByAccountIdAndSymbol(accountId, symbol);
    }

    // ------------------------------------------------------------------ admin

    public Account create(String name, String currency, BigDecimal initialCash) {
        return accounts.save(new Account(name, currency, initialCash));
    }

    /** Wipes positions and history and restores the starting cash. */
    public void reset(long accountId) {
        synchronized (locks.computeIfAbsent(accountId, k -> new Object())) {
            tx.executeWithoutResult(status -> {
                Account a = accounts.findById(accountId)
                        .orElseThrow(() -> new IllegalArgumentException("Unknown account " + accountId));
                positions.deleteByAccountId(accountId);
                trades.deleteByAccountId(accountId);
                a.setCash(a.getInitialCash());
            });
        }
        events.publishEvent(new AccountResetEvent(accountId));
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v).setScale(SCALE, RoundingMode.HALF_EVEN);
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
