package com.exchangedemo.account;

import com.exchangedemo.account.Dtos.OrderRequest;
import com.exchangedemo.account.Dtos.PortfolioView;
import com.exchangedemo.account.Dtos.TradeView;

/**
 * The port through which anything — the UI's REST controller or an automated agent — trades on a demo
 * account. Agents depend only on this interface, so they can later run out-of-process against the same
 * REST API with an HTTP implementation of this port, without changing strategy code.
 */
public interface TradingGateway {

    TradeView placeOrder(long accountId, OrderRequest order);

    PortfolioView portfolio(long accountId);
}
