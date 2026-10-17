import { Injectable, NgZone, computed, inject, signal } from '@angular/core';
import { Subject } from 'rxjs';
import { ApiService } from './api.service';
import { AgentDecision, Quote, TradeView } from './models';

const SPARK_POINTS = 60;

/**
 * Single Server-Sent-Events connection to the backend. Exposes live quotes as signals and
 * trades / agent decisions / account resets as event streams. EventSource reconnects automatically.
 */
@Injectable({ providedIn: 'root' })
export class StreamService {
  private readonly zone = inject(NgZone);
  private readonly api = inject(ApiService);

  readonly connected = signal(false);
  readonly quotes = signal<Record<string, Quote>>({});
  readonly quoteList = computed(() => Object.values(this.quotes()));
  /** +1 if the last tick went up, -1 if down, 0 unchanged. */
  readonly direction = signal<Record<string, number>>({});

  private readonly history = new Map<string, number[]>();
  private readonly historyVersion = signal(0);
  private historySeeded = false;

  readonly trades$ = new Subject<TradeView>();
  readonly decisions$ = new Subject<AgentDecision>();
  readonly resets$ = new Subject<number>();

  constructor() {
    this.connect();
  }

  /** Recent closes for a sparkline (reactive). */
  spark(symbol: string): number[] {
    this.historyVersion();
    return this.history.get(symbol) ?? [];
  }

  /** Load recent candles once so sparklines are populated immediately. */
  seedHistory(): void {
    if (this.historySeeded) {
      return;
    }
    this.historySeeded = true;
    this.api.instruments().subscribe(instruments => {
      for (const i of instruments) {
        this.api.candles(i.symbol).subscribe(candles => {
          const live = this.history.get(i.symbol) ?? [];
          this.history.set(i.symbol, [...candles.map(c => c.close), ...live].slice(-SPARK_POINTS));
          this.historyVersion.update(v => v + 1);
        });
      }
    });
  }

  private connect(): void {
    if (typeof EventSource === 'undefined') {
      return;
    }
    const es = new EventSource('/api/stream');
    es.onopen = () => this.zone.run(() => this.connected.set(true));
    es.onerror = () => this.zone.run(() => this.connected.set(false));
    es.addEventListener('quotes', e => this.zone.run(() => this.onQuotes(JSON.parse((e as MessageEvent).data) as Quote[])));
    es.addEventListener('trade', e => this.zone.run(() => this.trades$.next(JSON.parse((e as MessageEvent).data) as TradeView)));
    es.addEventListener('decision', e => this.zone.run(() => this.decisions$.next(JSON.parse((e as MessageEvent).data) as AgentDecision)));
    es.addEventListener('account-reset', e => this.zone.run(() => {
      const body = JSON.parse((e as MessageEvent).data) as { accountId: number };
      this.resets$.next(body.accountId);
    }));
  }

  private onQuotes(list: Quote[]): void {
    const prev = this.quotes();
    const next: Record<string, Quote> = {};
    const dir: Record<string, number> = { ...this.direction() };
    for (const q of list) {
      next[q.symbol] = q;
      const old = prev[q.symbol];
      if (old && old.last !== q.last) {
        dir[q.symbol] = q.last > old.last ? 1 : -1;
        const h = this.history.get(q.symbol) ?? [];
        h.push(q.last);
        if (h.length > SPARK_POINTS) {
          h.shift();
        }
        this.history.set(q.symbol, h);
      }
    }
    this.quotes.set(next);
    this.direction.set(dir);
    this.historyVersion.update(v => v + 1);
  }
}
