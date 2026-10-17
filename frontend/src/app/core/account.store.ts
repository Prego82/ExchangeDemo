import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, interval, tap } from 'rxjs';
import { ApiService } from './api.service';
import { OrderPayload, PortfolioView, PositionView, TradeView } from './models';
import { StreamService } from './stream.service';

/**
 * Client-side state of the demo account. The server portfolio is refreshed on every trade/reset event;
 * between refreshes, positions are re-valued locally against the live quote stream.
 */
@Injectable({ providedIn: 'root' })
export class AccountStore {
  private readonly api = inject(ApiService);
  private readonly stream = inject(StreamService);

  readonly accountId = signal<number | null>(null);
  readonly portfolio = signal<PortfolioView | null>(null);
  readonly trades = signal<TradeView[]>([]);

  /** Positions marked to the live bid. */
  readonly positions = computed<PositionView[]>(() => {
    const p = this.portfolio();
    const quotes = this.stream.quotes();
    if (!p) {
      return [];
    }
    return p.positions.map(pos => {
      const last = quotes[pos.symbol]?.bid ?? pos.lastPrice;
      const marketValue = pos.quantity * last;
      const unrealizedPnl = marketValue - pos.costBasis;
      return {
        ...pos,
        lastPrice: last,
        marketValue,
        unrealizedPnl,
        unrealizedPnlPct: pos.costBasis ? (unrealizedPnl / pos.costBasis) * 100 : 0,
      };
    });
  });

  readonly totals = computed(() => {
    const p = this.portfolio();
    if (!p) {
      return null;
    }
    const positionsValue = this.positions().reduce((s, x) => s + x.marketValue, 0);
    const unrealizedPnl = this.positions().reduce((s, x) => s + x.unrealizedPnl, 0);
    const equity = p.cash + positionsValue;
    const totalPnl = equity - p.initialCash;
    return {
      cash: p.cash,
      positionsValue,
      equity,
      unrealizedPnl,
      realizedPnl: p.realizedPnl,
      totalPnl,
      totalPnlPct: p.initialCash ? (totalPnl / p.initialCash) * 100 : 0,
      fees: p.fees,
      initialCash: p.initialCash,
    };
  });

  constructor() {
    this.api.accounts().subscribe(list => {
      if (list.length) {
        this.accountId.set(list[0].id);
        this.refresh();
      }
    });
    this.stream.trades$.subscribe(() => this.refresh());
    this.stream.resets$.subscribe(() => this.refresh());
    interval(15000).subscribe(() => this.refresh());
  }

  refresh(): void {
    const id = this.accountId();
    if (id == null) {
      return;
    }
    this.api.portfolio(id).subscribe(p => this.portfolio.set(p));
    this.api.trades(id, 200).subscribe(t => this.trades.set(t));
  }

  placeOrder(order: OrderPayload): Observable<TradeView> {
    const id = this.accountId();
    if (id == null) {
      throw new Error('Account not loaded yet');
    }
    return this.api.placeOrder(id, order).pipe(tap(() => this.refresh()));
  }

  reset(): Observable<void> {
    const id = this.accountId();
    if (id == null) {
      throw new Error('Account not loaded yet');
    }
    return this.api.resetAccount(id).pipe(tap(() => this.refresh()));
  }
}
