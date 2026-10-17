import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AccountStore } from './core/account.store';
import { StreamService } from './core/stream.service';
import { MoneyPipe, PctPipe } from './shared/format.pipes';

@Component({
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MoneyPipe, PctPipe],
  template: `
    <header class="topbar">
      <a class="brand" routerLink="/market">
        <svg viewBox="0 0 32 32" width="22" height="22" aria-hidden="true"><path d="M5 22l6-7 5 4 7-10 4 3" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>
        ExchangeDemo
      </a>
      <nav>
        <a routerLink="/market" routerLinkActive="active">Market</a>
        <a routerLink="/portfolio" routerLinkActive="active">Demo account</a>
        <a routerLink="/agents" routerLinkActive="active">Agents</a>
      </nav>
      <div class="right">
        @if (store.totals(); as t) {
          <span class="equity">
            <span class="muted">Equity</span>
            <b class="num">{{ t.equity | money }}</b>
            <span class="num" [class.pos]="t.totalPnl > 0" [class.neg]="t.totalPnl < 0">{{ t.totalPnlPct | pct }}</span>
          </span>
        }
        <span class="conn" [class.ok]="stream.connected()" [title]="stream.connected() ? 'Live stream connected' : 'Disconnected — retrying'">
          <span class="dot"></span>{{ stream.connected() ? 'LIVE' : 'OFFLINE' }}
        </span>
      </div>
    </header>
    <main>
      <router-outlet />
    </main>
    <footer class="muted">Demo account with virtual money · not investment advice</footer>
  `,
  styles: `
    .topbar { position: sticky; top: 0; z-index: 10; display: flex; align-items: center; gap: 28px; height: 60px; padding: 0 24px;
              background: color-mix(in srgb, var(--bg) 88%, transparent); backdrop-filter: blur(8px); border-bottom: 1px solid var(--line); }
    .brand { display: flex; align-items: center; gap: 8px; color: var(--accent); font-weight: 700; letter-spacing: .02em; text-decoration: none; }
    nav { display: flex; gap: 4px; }
    nav a { color: var(--muted); text-decoration: none; padding: 6px 12px; border-radius: 6px; font-weight: 500; }
    nav a:hover { color: var(--text); }
    nav a.active { color: var(--text); background: var(--panel-2); }
    .right { margin-left: auto; display: flex; align-items: center; gap: 18px; }
    .equity { display: flex; align-items: baseline; gap: 8px; font-size: 13px; }
    .equity b { font-size: 15px; }
    .conn { display: flex; align-items: center; gap: 6px; font: 600 11px var(--mono); color: var(--down); }
    .conn.ok { color: var(--up); }
    .dot { width: 8px; height: 8px; border-radius: 50%; background: currentColor; }
    .conn.ok .dot { animation: pulse 2s infinite; }
    @keyframes pulse { 50% { opacity: .35; } }
    main { padding: 20px 24px; max-width: 1800px; margin: 0 auto; }
    footer { text-align: center; font-size: 12px; padding: 16px; }
    @media (max-width: 760px) { .equity { display: none; } .topbar { gap: 12px; padding: 0 12px; } main { padding: 12px; } }
  `,
})
export class App {
  protected readonly stream = inject(StreamService);
  protected readonly store = inject(AccountStore);
}
