import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { AccountStore } from '../core/account.store';
import { ApiService } from '../core/api.service';
import { ASSET_CLASSES, AssetClass, Candle, MarketStatus, Quote } from '../core/models';
import { StreamService } from '../core/stream.service';
import { CandleChartComponent, TradeMarker } from '../shared/candle-chart.component';
import { AgoPipe, PctPipe, PricePipe } from '../shared/format.pipes';
import { OrderTicketComponent } from '../shared/order-ticket.component';
import { SparklineComponent } from '../shared/sparkline.component';

type Filter = 'ALL' | AssetClass;

@Component({
  selector: 'app-market-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SparklineComponent, CandleChartComponent, OrderTicketComponent, PricePipe, PctPipe, AgoPipe],
  template: `
    <section class="board">
      <header class="toolbar">
        <div class="tabs" role="tablist">
          <button role="tab" [class.active]="filter() === 'ALL'" (click)="filter.set('ALL')">
            All <span class="count">{{ stream.quoteList().length }}</span>
          </button>
          @for (c of classes; track c.key) {
            <button role="tab" [class.active]="filter() === c.key" (click)="filter.set(c.key)">
              {{ c.label }} <span class="count">{{ countOf(c.key) }}</span>
            </button>
          }
        </div>
        <input #q class="search" type="search" placeholder="Search symbol or name" (input)="search.set(q.value)" />
      </header>

      <div class="table-wrap panel">
        <table class="data">
          <thead>
            <tr>
              <th>Symbol</th><th class="hide-sm">Name</th><th class="r">Last</th><th class="r">Change</th>
              <th class="r hide-sm">Bid</th><th class="r hide-sm">Ask</th><th class="r hide-md">High</th><th class="r hide-md">Low</th>
              <th class="spark-col hide-sm">Trend</th><th class="hide-md">Source</th>
            </tr>
          </thead>
          <tbody>
            @for (r of rows(); track r.symbol) {
              <tr (click)="selected.set(r.symbol)" [class.selected]="selected() === r.symbol">
                <td><span class="sym">{{ r.symbol }}</span> <span class="cls">{{ r.assetClass }}</span></td>
                <td class="muted hide-sm">{{ r.name }}</td>
                <td class="r num" [class.flash-up]="dir(r.symbol) > 0" [class.flash-down]="dir(r.symbol) < 0">{{ r.last | price }}</td>
                <td class="r num" [class.pos]="r.changePct > 0" [class.neg]="r.changePct < 0">{{ r.changePct | pct }}</td>
                <td class="r num hide-sm">{{ r.bid | price }}</td>
                <td class="r num hide-sm">{{ r.ask | price }}</td>
                <td class="r num hide-md">{{ r.high | price }}</td>
                <td class="r num hide-md">{{ r.low | price }}</td>
                <td class="spark-col hide-sm"><app-sparkline [values]="stream.spark(r.symbol)" /></td>
                <td class="hide-md"><span class="badge" [class.live]="r.source !== 'SIMULATOR' && r.source !== 'SEED'">{{ r.source }}</span>
                  <small class="muted">{{ r.updatedAt | ago }}</small></td>
              </tr>
            } @empty {
              <tr><td colspan="10" class="muted">Waiting for market data… is the backend running on :8080?</td></tr>
            }
          </tbody>
        </table>
      </div>
    </section>

    <aside class="detail">
      @if (selectedQuote(); as s) {
        <div class="panel">
          <div class="quote-head">
            <div>
              <h2>{{ s.symbol }}</h2>
              <div class="muted">{{ s.name }}</div>
            </div>
            <div class="r">
              <div class="big num">{{ s.last | price }}</div>
              <div class="num" [class.pos]="s.changePct > 0" [class.neg]="s.changePct < 0">{{ s.changePct | pct }}</div>
            </div>
          </div>
          <app-candle-chart [candles]="candles()" [markers]="markers()" />
          <div class="muted small">{{ status()?.candleSeconds }}s candles · ▲ buys / ▼ sells on this account</div>
        </div>
        <div class="panel">
          <h3>Trade {{ s.symbol }}</h3>
          <app-order-ticket [symbol]="s.symbol" />
        </div>
      }
      @if (status(); as st) {
        <div class="panel feeds">
          <h3>Data feeds <span class="badge">{{ st.mode }}</span></h3>
          @for (f of st.feeds; track f.feed) {
            <div class="feed">
              <span class="dot" [class.ok]="f.healthy"></span>
              <b>{{ f.feed }}</b>
              <span class="muted small">{{ f.healthy ? 'ok · ' + (f.lastSuccess | ago) : (f.lastError ?? 'down') }}</span>
            </div>
          }
        </div>
      }
    </aside>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr) 420px; gap: 16px; align-items: start; }
    @media (max-width: 1200px) { :host { grid-template-columns: 1fr; } }
    .toolbar { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 12px; }
    .search { max-width: 260px; }
    .table-wrap { padding: 0; overflow-x: auto; }
    tbody tr { cursor: pointer; }
    .sym { font: 600 13px var(--mono); }
    .cls { font-size: 10px; color: var(--muted); letter-spacing: .05em; }
    .spark-col { width: 120px; }
    .quote-head { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 8px; }
    .quote-head h2 { margin: 0; font: 600 22px var(--mono); }
    .big { font-size: 24px; font-weight: 600; }
    .detail { display: flex; flex-direction: column; gap: 16px; position: sticky; top: 76px; }
    .feeds .feed { display: flex; align-items: center; gap: 8px; padding: 4px 0; }
    .dot { width: 8px; height: 8px; border-radius: 50%; background: var(--down); }
    .dot.ok { background: var(--up); }
    .small { font-size: 12px; }
  `,
})
export class MarketPage {
  protected readonly stream = inject(StreamService);
  private readonly api = inject(ApiService);
  private readonly store = inject(AccountStore);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly classes = ASSET_CLASSES;
  protected readonly filter = signal<Filter>('ALL');
  protected readonly search = signal('');
  protected readonly selected = signal('BTC-USD');
  protected readonly candles = signal<Candle[]>([]);
  protected readonly status = signal<MarketStatus | null>(null);

  protected readonly rows = computed(() => {
    const f = this.filter();
    const s = this.search().trim().toLowerCase();
    return this.stream
      .quoteList()
      .filter(q => f === 'ALL' || q.assetClass === f)
      .filter(q => !s || q.symbol.toLowerCase().includes(s) || q.name.toLowerCase().includes(s));
  });

  protected readonly selectedQuote = computed<Quote | undefined>(() => this.stream.quotes()[this.selected()]);

  protected readonly markers = computed<TradeMarker[]>(() =>
    this.store
      .trades()
      .filter(t => t.symbol === this.selected())
      .map(t => ({ time: new Date(t.executedAt).getTime(), side: t.side, price: t.price })),
  );

  constructor() {
    this.stream.seedHistory();
    effect(() => this.loadCandles(this.selected()));
    this.loadStatus();
    interval(5000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.loadCandles(this.selected());
        this.loadStatus();
      });
  }

  protected countOf(c: AssetClass): number {
    return this.stream.quoteList().filter(q => q.assetClass === c).length;
  }

  protected dir(symbol: string): number {
    return this.stream.direction()[symbol] ?? 0;
  }

  private loadCandles(symbol: string): void {
    this.api.candles(symbol).subscribe(c => {
      if (symbol === this.selected()) {
        this.candles.set(c);
      }
    });
  }

  private loadStatus(): void {
    this.api.marketStatus().subscribe(s => this.status.set(s));
  }
}
