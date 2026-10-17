package com.exchangedemo.api;

import com.exchangedemo.account.AccountService;
import com.exchangedemo.account.Dtos.AccountSummary;
import com.exchangedemo.account.Dtos.ManualOrder;
import com.exchangedemo.account.Dtos.OrderRequest;
import com.exchangedemo.account.Dtos.PortfolioView;
import com.exchangedemo.account.Dtos.TradeView;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public List<AccountSummary> list() {
        return accounts.accounts();
    }

    @GetMapping("/{id}/portfolio")
    public PortfolioView portfolio(@PathVariable long id) {
        return accounts.portfolio(id);
    }

    @GetMapping("/{id}/trades")
    public List<TradeView> trades(@PathVariable long id, @RequestParam(defaultValue = "100") int limit) {
        return accounts.trades(id, limit);
    }

    @PostMapping("/{id}/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public TradeView order(@PathVariable long id, @Valid @RequestBody ManualOrder order) {
        return accounts.placeOrder(id, OrderRequest.manual(order.symbol(), order.side(), order.quantity(), order.notional()));
    }

    @PostMapping("/{id}/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@PathVariable long id) {
        accounts.reset(id);
    }
}
