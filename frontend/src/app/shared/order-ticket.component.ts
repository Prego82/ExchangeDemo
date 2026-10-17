import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AccountStore } from '../core/account.store';
import { errorMessage } from '../core/api.service';
import { AssetClass, Quote, Side } from '../core/models';
import { StreamService } from '../core/stream.service';
import { MoneyPipe, PricePipe, QtyPipe } from './format.pipes';

/** Commission in basis points — mirrors AssetClass.feeBps on the backend (estimate only). */
const FEE_BPS: Record<AssetClass, number> = { STOCK: 5, ETF: 3, CRYPTO: 10, FX: 2 };

@Component({
  selector: 'app-order-ticket',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, PricePipe, MoneyPipe, QtyPipe],
  template: `
    <div class="ticket">
      <div class="head">
        <span class="sym">{{ symbol() }}</span>
        @if (quote(); as q) {
          <span class="muted">{{ q.name }}</span>
        }
      </div>

      <div class="sides">
        <button type="button" class="side buy" [class.active]="side() === 'BUY'" (click)="side.set('BUY')">
          <small>Buy at ask</small><b>{{ quote()?.ask | price }}</b>
        </button>
        <button type="button" class="side sell" [class.active]="side() === 'SELL'" (click)="side.set('SELL')">
          <small>Sell at bid</small><b>{{ quote()?.bid | price }}</b>
        </button>
      </div>

      <div class="mode">
        <label><input type="radio" name="mode-{{ symbol() }}" value="USD" [ngModel]="mode()" (ngModelChange)="mode.set($event)"> Amount (USD)</label>
        <label><input type="radio" name="mode-{{ symbol() }}" value="QTY" [ngModel]="mode()" (ngModelChange)="mode.set($event)"> Quantity</label>
      </div>

      <input class="amount" type="number" min="0" step="any" [ngModel]="amount()" (ngModelChange)="amount.set($event)"
             [placeholder]="mode() === 'USD' ? 'e.g. 1000' : 'e.g. 10'" />

      <div class="quick">
        @if (mode() === 'USD') {
          @for (v of [500, 1000, 5000, 10000]; track v) {
            <button type="button" (click)="amount.set(v)">{{ v | money }}</button>
          }
        }
        @if (held() > 0) {
          <button type="button" (click)="sellAll()">Sell all ({{ held() | qty }})</button>
        }
      </div>

      <dl class="est">
        <dt>Est. quantity</dt><dd>{{ estQty() | qty }}</dd>
        <dt>Est. notional</dt><dd>{{ estNotional() | money }}</dd>
        <dt>Est. fee</dt><dd>{{ estFee() | money }}</dd>
        <dt>Available cash</dt><dd>{{ store.portfolio()?.cash | money }}</dd>
        <dt>Position</dt><dd>{{ held() | qty }}</dd>
      </dl>

      <button type="button" class="submit" [class.buy]="side() === 'BUY'" [class.sell]="side() === 'SELL'"
              [disabled]="busy() || !(amount() > 0)" (click)="submit()">
        {{ busy() ? 'Sending…' : (side() === 'BUY' ? 'Buy ' : 'Sell ') + symbol() }}
      </button>

      @if (message(); as m) {
        <div class="msg" [class.err]="isError()">{{ m }}</div>
      }
    </div>
  `,
  styles: `
    .ticket { display: flex; flex-direction: column; gap: 12px; }
    .head { display: flex; align-items: baseline; gap: 10px; }
    .sym { font: 600 18px var(--mono); }
    .sides { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
    .side { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; padding: 10px 12px;
            border: 1px solid var(--line); border-radius: 8px; background: var(--panel-2); color: var(--text); cursor: pointer; }
    .side small { color: var(--muted); font-size: 11px; text-transform: uppercase; letter-spacing: .06em; }
    .side b { font: 600 16px var(--mono); }
    .side.buy.active { border-color: var(--up); box-shadow: inset 0 0 0 1px var(--up); }
    .side.sell.active { border-color: var(--down); box-shadow: inset 0 0 0 1px var(--down); }
    .mode { display: flex; gap: 16px; color: var(--muted); font-size: 13px; }
    .amount { font: 500 16px var(--mono); }
    .quick { display: flex; flex-wrap: wrap; gap: 6px; }
    .quick button { font-size: 12px; padding: 4px 8px; }
    .est { display: grid; grid-template-columns: 1fr auto; gap: 4px 12px; margin: 0; font-size: 13px; }
    .est dt { color: var(--muted); } .est dd { margin: 0; text-align: right; font-family: var(--mono); }
    .submit { padding: 12px; font-weight: 600; font-size: 15px; border: none; color: #0b0f14; }
    .submit.buy { background: var(--up); } .submit.sell { background: var(--down); }
    .submit:disabled { opacity: .45; cursor: not-allowed; }
    .msg { font-size: 13px; color: var(--up); } .msg.err { color: var(--down); }
  `,
})
export class OrderTicketComponent {
  protected readonly store = inject(AccountStore);
  private readonly stream = inject(StreamService);

  readonly symbol = input.required<string>();

  protected readonly side = signal<Side>('BUY');
  protected readonly mode = signal<'USD' | 'QTY'>('USD');
  protected readonly amount = signal<number>(1000);
  protected readonly busy = signal(false);
  protected readonly message = signal<string | null>(null);
  protected readonly isError = signal(false);

  protected readonly quote = computed<Quote | undefined>(() => this.stream.quotes()[this.symbol()]);
  protected readonly held = computed(
    () => this.store.portfolio()?.positions.find(p => p.symbol === this.symbol())?.quantity ?? 0,
  );
  private readonly px = computed(() => {
    const q = this.quote();
    return q ? (this.side() === 'BUY' ? q.ask : q.bid) : 0;
  });
  protected readonly estQty = computed(() => {
    const a = Number(this.amount()) || 0;
    const px = this.px();
    return this.mode() === 'QTY' ? a : px ? a / px : 0;
  });
  protected readonly estNotional = computed(() => this.estQty() * this.px());
  protected readonly estFee = computed(() => {
    const q = this.quote();
    return q ? (this.estNotional() * FEE_BPS[q.assetClass]) / 10000 : 0;
  });

  protected sellAll(): void {
    this.side.set('SELL');
    this.mode.set('QTY');
    this.amount.set(this.held());
  }

  protected submit(): void {
    const a = Number(this.amount());
    if (!(a > 0)) {
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    this.store
      .placeOrder({
        symbol: this.symbol(),
        side: this.side(),
        quantity: this.mode() === 'QTY' ? a : null,
        notional: this.mode() === 'USD' ? a : null,
      })
      .subscribe({
        next: t => {
          this.busy.set(false);
          this.isError.set(false);
          this.message.set(`Filled: ${t.side} ${+t.quantity.toFixed(6)} ${t.symbol} @ ${t.price}`);
        },
        error: e => {
          this.busy.set(false);
          this.isError.set(true);
          this.message.set(errorMessage(e));
        },
      });
  }
}
