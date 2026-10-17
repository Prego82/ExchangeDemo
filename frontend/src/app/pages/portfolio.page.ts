import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AccountStore } from '../core/account.store';
import { ApiService, errorMessage } from '../core/api.service';
import { AgentView, PositionView } from '../core/models';
import { StreamService } from '../core/stream.service';
import { MoneyPipe, PctPipe, PricePipe, QtyPipe } from '../shared/format.pipes';
import { OrderTicketComponent } from '../shared/order-ticket.component';

@Component({
  selector: 'app-portfolio-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, DatePipe, OrderTicketComponent, MoneyPipe, PctPipe, PricePipe, QtyPipe],
  template: `
    <section class="main">
      @if (store.totals(); as t) {
        <div class="cards">
          <div class="card"><span>Equity</span><b class="num">{{ t.equity | money }}</b><small class="muted">started at {{ t.initialCash | money }}</small></div>
          <div class="card"><span>Total P&amp;L</span><b class="num" [class.pos]="t.totalPnl > 0" [class.neg]="t.totalPnl < 0">{{ t.totalPnl | money: true }}</b>
            <small class="num" [class.pos]="t.totalPnl > 0" [class.neg]="t.totalPnl < 0">{{ t.totalPnlPct | pct }}</small></div>
          <div class="card"><span>Cash</span><b class="num">{{ t.cash | money }}</b><small class="muted">fees paid {{ t.fees | money }}</small></div>
          <div class="card"><span>Invested</span><b class="num">{{ t.positionsValue | money }}</b>
            <small class="muted">{{ store.positions().length }} open positions</small></div>
          <div class="card"><span>Unrealised</span><b class="num" [class.pos]="t.unrealizedPnl > 0" [class.neg]="t.unrealizedPnl < 0">{{ t.unrealizedPnl | money: true }}</b>
            <small class="muted">realised {{ t.realizedPnl | money: true }}</small></div>
        </div>
      }

      <div class="panel">
        <div class="panel-head">
          <h3>Open positions</h3>
          <button class="ghost danger" (click)="reset()">Reset account</button>
        </div>
        <div class="table-wrap">
          <table class="data">
            <thead><tr>
              <th>Symbol</th><th class="r">Qty</th><th class="r">Avg cost</th><th class="r">Last (bid)</th>
              <th class="r">Value</th><th class="r">Unrealised</th><th>Managed by</th><th></th>
            </tr></thead>
            <tbody>
              @for (p of store.positions(); track p.symbol) {
                <tr [class.selected]="ticketSymbol() === p.symbol" (click)="ticketSymbol.set(p.symbol)">
                  <td><span class="sym">{{ p.symbol }}</span> <span class="cls">{{ p.assetClass }}</span></td>
                  <td class="r num">{{ p.quantity | qty }}</td>
                  <td class="r num">{{ p.averagePrice | price }}</td>
                  <td class="r num">{{ p.lastPrice | price }}</td>
                  <td class="r num">{{ p.marketValue | money }}</td>
                  <td class="r num" [class.pos]="p.unrealizedPnl > 0" [class.neg]="p.unrealizedPnl < 0">
                    {{ p.unrealizedPnl | money: true }} <small>({{ p.unrealizedPnlPct | pct }})</small></td>
                  <td>{{ owner(p) }}</td>
                  <td class="r"><button class="small" (click)="close(p); $event.stopPropagation()">Close</button></td>
                </tr>
              } @empty {
                <tr><td colspan="8" class="muted">No open positions. Place an order on the right or start an agent.</td></tr>
              }
            </tbody>
          </table>
        </div>
        @if (error(); as e) { <div class="neg small">{{ e }}</div> }
      </div>

      <div class="panel">
        <div class="panel-head">
          <h3>Trade history</h3>
          <select [ngModel]="historyFilter()" (ngModelChange)="historyFilter.set($event)">
            <option value="ALL">All trades</option>
            <option value="MANUAL">Manual only</option>
            <option value="AGENT">Agents only</option>
          </select>
        </div>
        <div class="table-wrap">
          <table class="data">
            <thead><tr>
              <th>Time</th><th>Side</th><th>Symbol</th><th class="r">Qty</th><th class="r">Price</th>
              <th class="r">Notional</th><th class="r">Fee</th><th class="r">Realised</th><th>By</th><th class="hide-md">Reason</th>
            </tr></thead>
            <tbody>
              @for (t of history(); track t.id) {
                <tr>
                  <td class="num muted">{{ t.executedAt | date: 'MMM d HH:mm:ss' }}</td>
                  <td><span class="side" [class.buy]="t.side === 'BUY'" [class.sell]="t.side === 'SELL'">{{ t.side }}</span></td>
                  <td class="sym">{{ t.symbol }}</td>
                  <td class="r num">{{ t.quantity | qty }}</td>
                  <td class="r num">{{ t.price | price }}</td>
                  <td class="r num">{{ t.notional | money }}</td>
                  <td class="r num muted">{{ t.fee | money }}</td>
                  <td class="r num" [class.pos]="(t.realizedPnl ?? 0) > 0" [class.neg]="(t.realizedPnl ?? 0) < 0">
                    {{ t.realizedPnl === null ? '' : (t.realizedPnl | money: true) }}</td>
                  <td>{{ t.agentName ?? 'You' }}</td>
                  <td class="muted small hide-md reason">{{ t.reason }}</td>
                </tr>
              } @empty {
                <tr><td colspan="10" class="muted">No trades yet.</td></tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <aside class="panel side-ticket">
      <h3>New order</h3>
      <select [ngModel]="ticketSymbol()" (ngModelChange)="ticketSymbol.set($event)">
        @for (q of stream.quoteList(); track q.symbol) {
          <option [value]="q.symbol">{{ q.symbol }} — {{ q.name }}</option>
        }
      </select>
      <app-order-ticket [symbol]="ticketSymbol()" />
    </aside>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr) 380px; gap: 16px; align-items: start; }
    @media (max-width: 1200px) { :host { grid-template-columns: 1fr; } }
    .main { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
    .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 12px; }
    .card { background: var(--panel); border: 1px solid var(--line); border-radius: 10px; padding: 14px 16px;
            display: flex; flex-direction: column; gap: 4px; }
    .card span { color: var(--muted); font-size: 12px; text-transform: uppercase; letter-spacing: .06em; }
    .card b { font-size: 22px; font-weight: 600; }
    .card small { font-size: 12px; }
    .panel-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
    .panel-head select { width: auto; }
    .table-wrap { overflow-x: auto; }
    .sym { font: 600 13px var(--mono); }
    .cls { font-size: 10px; color: var(--muted); }
    .side { font: 600 11px var(--mono); padding: 2px 6px; border-radius: 4px; }
    .side.buy { background: color-mix(in srgb, var(--up) 18%, transparent); color: var(--up); }
    .side.sell { background: color-mix(in srgb, var(--down) 18%, transparent); color: var(--down); }
    .reason { max-width: 320px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .side-ticket { display: flex; flex-direction: column; gap: 12px; position: sticky; top: 76px; }
    .small { font-size: 12px; }
  `,
})
export class PortfolioPage {
  protected readonly store = inject(AccountStore);
  protected readonly stream = inject(StreamService);
  private readonly api = inject(ApiService);

  protected readonly ticketSymbol = signal('AAPL');
  protected readonly historyFilter = signal<'ALL' | 'MANUAL' | 'AGENT'>('ALL');
  protected readonly error = signal<string | null>(null);
  private readonly agents = signal<AgentView[]>([]);

  protected readonly history = computed(() => {
    const f = this.historyFilter();
    return this.store.trades().filter(t => f === 'ALL' || (f === 'AGENT') === (t.agentId !== null));
  });

  constructor() {
    this.store.refresh();
    this.api.agents().subscribe(a => this.agents.set(a));
  }

  protected owner(p: PositionView): string {
    if (p.ownerAgentId === null) {
      return 'You';
    }
    return this.agents().find(a => a.id === p.ownerAgentId)?.name ?? `Agent #${p.ownerAgentId}`;
  }

  protected close(p: PositionView): void {
    this.error.set(null);
    this.store.placeOrder({ symbol: p.symbol, side: 'SELL', quantity: p.quantity }).subscribe({
      error: e => this.error.set(errorMessage(e)),
    });
  }

  protected reset(): void {
    if (confirm('Reset the demo account? All positions and trade history will be deleted and cash restored.')) {
      this.store.reset().subscribe({ error: e => this.error.set(errorMessage(e)) });
    }
  }
}
