import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal } from '@angular/core';
import { DatePipe, KeyValuePipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, interval } from 'rxjs';
import { ApiService, errorMessage } from '../core/api.service';
import { AgentDecision, AgentView, Instrument, StrategyInfo, SymbolMonitor } from '../core/models';
import { StreamService } from '../core/stream.service';
import { MoneyPipe, PctPipe, PricePipe } from '../shared/format.pipes';
import { AgentFormComponent } from './agent-form.component';

const FEED_SIZE = 60;

@Component({
  selector: 'app-agents-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AgentFormComponent, DatePipe, KeyValuePipe, MoneyPipe, PctPipe, PricePipe],
  template: `
    <section class="list">
      <div class="list-head">
        <h3>Agents</h3>
        <button class="primary small" (click)="startCreate()">+ New agent</button>
      </div>
      @for (a of agents(); track a.id) {
        <button class="agent" [class.selected]="selectedId() === a.id" (click)="select(a.id)">
          <div class="row">
            <b>{{ a.name }}</b>
            <span class="status" [class.running]="a.status === 'RUNNING'">{{ a.status }}</span>
          </div>
          <div class="muted small">{{ a.strategyName }}</div>
          <div class="muted small mono">{{ a.symbols.join(' · ') }}</div>
          <div class="row stats">
            <span>P&amp;L <b class="num" [class.pos]="pnl(a) > 0" [class.neg]="pnl(a) < 0">{{ pnl(a) | money: true }}</b></span>
            <span>{{ a.stats.trades }} trades</span>
            <span>{{ a.stats.openPositions }} open</span>
          </div>
        </button>
      } @empty {
        <p class="muted">No agents yet.</p>
      }
    </section>

    <section class="detail">
      @if (editing()) {
        <div class="panel">
          <app-agent-form
            [agent]="editing() === 'edit' ? (selected() ?? null) : null"
            [strategies]="strategies()"
            [instruments]="instruments()"
            (saved)="onSaved($event)"
            (cancelled)="editing.set(null)" />
        </div>
      } @else {
      @if (selected(); as a) {
        <div class="panel">
          <div class="detail-head">
            <div>
              <h2>{{ a.name }}</h2>
              <div class="muted">{{ a.strategyName }} · account #{{ a.accountId }}</div>
            </div>
            <div class="buttons">
              @if (a.status === 'RUNNING') {
                <button class="danger" (click)="stop(a)">■ Stop</button>
              } @else {
                <button class="go" (click)="start(a)">▶ Start</button>
              }
              <button class="ghost" (click)="editing.set('edit')" [disabled]="a.status === 'RUNNING'" title="Stop the agent to edit it">Edit</button>
              <button class="ghost danger" (click)="remove(a)" [disabled]="a.status === 'RUNNING'">Delete</button>
            </div>
          </div>
          @if (error(); as e) { <div class="neg small">{{ e }}</div> }

          <div class="kpis">
            <div><span>Realised</span><b class="num" [class.pos]="a.stats.realizedPnl > 0" [class.neg]="a.stats.realizedPnl < 0">{{ a.stats.realizedPnl | money: true }}</b></div>
            <div><span>Unrealised</span><b class="num" [class.pos]="a.stats.unrealizedPnl > 0" [class.neg]="a.stats.unrealizedPnl < 0">{{ a.stats.unrealizedPnl | money: true }}</b></div>
            <div><span>Win rate</span><b class="num">{{ a.stats.closedTrades ? (a.stats.winRatePct.toFixed(0) + '%') : '—' }}</b></div>
            <div><span>Closed / total</span><b class="num">{{ a.stats.closedTrades }} / {{ a.stats.trades }}</b></div>
          </div>

          <div class="config">
            <span>Allocation <b>{{ a.allocationPct }}%</b></span>
            <span>Stop-loss <b>{{ a.stopLossPct || 'off' }}{{ a.stopLossPct ? '%' : '' }}</b></span>
            <span>Take-profit <b>{{ a.takeProfitPct || 'off' }}{{ a.takeProfitPct ? '%' : '' }}</b></span>
            <span>Trailing <b>{{ a.trailingStopPct || 'off' }}{{ a.trailingStopPct ? '%' : '' }}</b></span>
            <span>Max positions <b>{{ a.maxOpenPositions }}</b></span>
            <span>Cooldown <b>{{ a.cooldownSeconds }}s</b></span>
            @for (p of a.params | keyvalue; track p.key) {
              <span>{{ p.key }} <b>{{ p.value }}</b></span>
            }
          </div>
        </div>

        <div class="panel">
          <h3>Market monitor <span class="muted small">what the agent sees on each evaluation</span></h3>
          <div class="table-wrap">
            <table class="data">
              <thead><tr><th>Symbol</th><th class="r">Price</th><th>Signal</th><th>Reasoning</th><th class="hide-md">Indicators</th><th>Pos.</th></tr></thead>
              <tbody>
                @for (m of monitor(); track m.symbol) {
                  <tr>
                    <td class="mono"><b>{{ m.symbol }}</b></td>
                    <td class="r num">{{ m.price | price }}</td>
                    <td><span class="signal" [class]="'signal ' + m.signal">{{ m.signal }}</span></td>
                    <td class="small">{{ m.reason }}</td>
                    <td class="small mono muted hide-md">
                      @for (i of m.indicators | keyvalue; track i.key) { {{ i.key }}={{ i.value }}&nbsp; }
                      @if (m.signal === 'WAIT') { {{ m.bars }}/{{ m.requiredBars }} bars }
                    </td>
                    <td>{{ m.inPosition ? '●' : '' }}</td>
                  </tr>
                } @empty {
                  <tr><td colspan="6" class="muted">{{ a.status === 'RUNNING' ? 'First evaluation pending…' : 'Start the agent to see its live analysis.' }}</td></tr>
                }
              </tbody>
            </table>
          </div>
        </div>

        <div class="panel">
          <h3>Decision log</h3>
          <ul class="log">
            @for (d of decisions(); track d.sequence) {
              <li>
                <span class="time num">{{ d.time | date: 'HH:mm:ss' }}</span>
                <span [class]="'tag ' + d.type">{{ d.type }}</span>
                <b class="mono">{{ d.symbol ?? '' }}</b>
                <span class="reason">{{ d.reason }}</span>
                @if (d.price !== null) { <span class="num muted">&#64; {{ d.price | price }}</span> }
              </li>
            } @empty {
              <li class="muted">No decisions yet.</li>
            }
          </ul>
        </div>
      } @else {
        <div class="panel muted">Select an agent, or create a new one.</div>
      }
      }
    </section>

    <aside class="panel feed">
      <h3>Live agent activity</h3>
      <ul class="log">
        @for (d of feed(); track d.sequence) {
          <li>
            <span class="time num">{{ d.time | date: 'HH:mm:ss' }}</span>
            <span [class]="'tag ' + d.type">{{ d.type }}</span>
            <b>{{ d.agentName }}</b> <span class="mono">{{ d.symbol ?? '' }}</span>
            <div class="reason muted">{{ d.reason }}</div>
          </li>
        } @empty {
          <li class="muted">Waiting for agents to act…</li>
        }
      </ul>
    </aside>
  `,
  styles: `
    :host { display: grid; grid-template-columns: 300px minmax(0, 1fr) 340px; gap: 16px; align-items: start; }
    @media (max-width: 1300px) { :host { grid-template-columns: 280px minmax(0, 1fr); } .feed { grid-column: 1 / -1; } }
    @media (max-width: 800px) { :host { grid-template-columns: 1fr; } }
    .list { display: flex; flex-direction: column; gap: 8px; }
    .list-head { display: flex; justify-content: space-between; align-items: center; }
    .list-head h3 { margin: 0; }
    .agent { text-align: left; display: flex; flex-direction: column; gap: 4px; padding: 12px; background: var(--panel);
             border: 1px solid var(--line); border-radius: 10px; color: var(--text); cursor: pointer; }
    .agent.selected { border-color: var(--accent); }
    .row { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
    .stats { font-size: 12px; color: var(--muted); margin-top: 4px; }
    .status { font: 600 10px var(--mono); padding: 2px 6px; border-radius: 4px; background: var(--panel-2); color: var(--muted); }
    .status.running { background: color-mix(in srgb, var(--up) 20%, transparent); color: var(--up); }
    .detail { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
    .detail-head { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
    .detail-head h2 { margin: 0; }
    .buttons { display: flex; gap: 8px; align-items: flex-start; }
    .kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin: 16px 0; }
    .kpis div { display: flex; flex-direction: column; gap: 2px; }
    .kpis span { font-size: 11px; color: var(--muted); text-transform: uppercase; letter-spacing: .06em; }
    .kpis b { font-size: 18px; }
    .config { display: flex; flex-wrap: wrap; gap: 6px 16px; font-size: 12px; color: var(--muted); }
    .config b { color: var(--text); font-family: var(--mono); font-weight: 500; }
    .table-wrap { overflow-x: auto; }
    .signal { font: 600 11px var(--mono); padding: 2px 6px; border-radius: 4px; background: var(--panel-2); color: var(--muted); }
    .signal.BUY { color: var(--up); } .signal.SELL { color: var(--down); } .signal.WAIT { color: var(--accent); }
    .log { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 6px; max-height: 520px; overflow-y: auto; font-size: 13px; }
    .log li { padding: 6px 0; border-bottom: 1px solid var(--line); }
    .time { color: var(--muted); margin-right: 6px; }
    .tag { font: 600 10px var(--mono); padding: 2px 5px; border-radius: 4px; margin-right: 6px; background: var(--panel-2); color: var(--muted); }
    .tag.BUY { color: var(--up); } .tag.SELL, .tag.STOP_LOSS { color: var(--down); }
    .tag.TAKE_PROFIT, .tag.TRAILING_STOP { color: var(--accent); }
    .tag.REJECTED, .tag.ERROR { color: var(--down); background: color-mix(in srgb, var(--down) 12%, transparent); }
    .reason { margin-left: 4px; }
    .feed { position: sticky; top: 76px; }
    .feed .reason { margin: 2px 0 0; font-size: 12px; }
    .mono { font-family: var(--mono); }
    .small { font-size: 12px; }
    button.small { padding: 6px 10px; font-size: 13px; }
  `,
})
export class AgentsPage {
  private readonly api = inject(ApiService);
  private readonly stream = inject(StreamService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly agents = signal<AgentView[]>([]);
  protected readonly strategies = signal<StrategyInfo[]>([]);
  protected readonly instruments = signal<Instrument[]>([]);
  protected readonly selectedId = signal<number | null>(null);
  protected readonly editing = signal<'new' | 'edit' | null>(null);
  protected readonly monitor = signal<SymbolMonitor[]>([]);
  protected readonly decisions = signal<AgentDecision[]>([]);
  protected readonly feed = signal<AgentDecision[]>([]);
  protected readonly error = signal<string | null>(null);

  protected readonly selected = computed(() => this.agents().find(a => a.id === this.selectedId()));

  constructor() {
    this.api.strategies().subscribe(s => this.strategies.set(s));
    this.api.instruments().subscribe(i => this.instruments.set(i));
    this.api.allDecisions(FEED_SIZE).subscribe(d => this.feed.set(d));
    this.loadAgents();

    effect(() => {
      const id = this.selectedId();
      if (id !== null) {
        this.loadDetail(id);
      }
    });

    this.stream.decisions$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(d => {
      this.feed.update(f => [d, ...f].slice(0, FEED_SIZE));
      if (d.agentId === this.selectedId()) {
        this.decisions.update(list => [d, ...list].slice(0, 200));
      }
    });
    this.stream.trades$
      .pipe(debounceTime(500), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.loadAgents());
    interval(5000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.loadAgents();
        const id = this.selectedId();
        if (id !== null) {
          this.api.agentMonitor(id).subscribe(m => this.monitor.set(m));
        }
      });
  }

  protected pnl(a: AgentView): number {
    return a.stats.realizedPnl + a.stats.unrealizedPnl;
  }

  protected select(id: number): void {
    this.editing.set(null);
    this.error.set(null);
    this.selectedId.set(id);
  }

  protected startCreate(): void {
    this.editing.set('new');
  }

  protected onSaved(a: AgentView): void {
    this.editing.set(null);
    this.loadAgents();
    this.selectedId.set(a.id);
  }

  protected start(a: AgentView): void {
    this.api.startAgent(a.id).subscribe({ next: v => this.replace(v), error: e => this.error.set(errorMessage(e)) });
  }

  protected stop(a: AgentView): void {
    this.api.stopAgent(a.id).subscribe({ next: v => this.replace(v), error: e => this.error.set(errorMessage(e)) });
  }

  protected remove(a: AgentView): void {
    if (!confirm(`Delete agent "${a.name}"? Its open positions stay in the account and become manually managed.`)) {
      return;
    }
    this.api.deleteAgent(a.id).subscribe({
      next: () => {
        this.selectedId.set(null);
        this.loadAgents();
      },
      error: e => this.error.set(errorMessage(e)),
    });
  }

  private replace(v: AgentView): void {
    this.agents.update(list => list.map(x => (x.id === v.id ? v : x)));
  }

  private loadAgents(): void {
    this.api.agents().subscribe(list => {
      this.agents.set(list);
      if (this.selectedId() === null && list.length) {
        this.selectedId.set(list[0].id);
      }
    });
  }

  private loadDetail(id: number): void {
    this.monitor.set([]);
    this.decisions.set([]);
    this.api.agentMonitor(id).subscribe(m => this.monitor.set(m));
    this.api.agentDecisions(id, 200).subscribe(d => this.decisions.set(d));
  }
}
