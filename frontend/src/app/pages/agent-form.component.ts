import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService, errorMessage } from '../core/api.service';
import { ASSET_CLASSES, AgentRequest, AgentView, Instrument, StrategyInfo, StrategyType } from '../core/models';

/** Create / edit form for an automated agent. */
@Component({
  selector: 'app-agent-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule],
  template: `
    <form class="form" (ngSubmit)="save()">
      <h3>{{ agent() ? 'Edit ' + agent()!.name : 'New agent' }}</h3>

      <label>Name
        <input name="name" [ngModel]="name()" (ngModelChange)="name.set($event)" required maxlength="100" />
      </label>

      <label>Strategy
        <select name="strategy" [ngModel]="strategy()" (ngModelChange)="onStrategy($event)">
          @for (s of strategies(); track s.type) {
            <option [ngValue]="s.type">{{ s.name }}</option>
          }
        </select>
      </label>
      @if (strategyInfo(); as si) {
        <p class="muted small">{{ si.description }}</p>
        <div class="grid">
          @for (k of paramKeys(); track k) {
            <label>{{ k }}
              <input type="number" step="any" [name]="'p_' + k" [ngModel]="params()[k]" (ngModelChange)="setParam(k, $event)" />
            </label>
          }
        </div>
      }

      <fieldset>
        <legend>Instruments to watch</legend>
        @for (c of classes; track c.key) {
          <div class="group">
            <span class="muted small">{{ c.label }}</span>
            <div class="chips">
              @for (i of byClass(c.key); track i.symbol) {
                <button type="button" class="chip" [class.on]="symbols().includes(i.symbol)" (click)="toggle(i.symbol)">{{ i.symbol }}</button>
              }
            </div>
          </div>
        }
      </fieldset>

      <fieldset>
        <legend>Position sizing &amp; risk</legend>
        <div class="grid">
          <label>Allocation per trade (% equity)
            <input type="number" name="alloc" min="0.5" max="100" step="0.5" [ngModel]="allocationPct()" (ngModelChange)="allocationPct.set($event)" />
          </label>
          <label>Max open positions
            <input type="number" name="maxpos" min="1" max="50" [ngModel]="maxOpenPositions()" (ngModelChange)="maxOpenPositions.set($event)" />
          </label>
          <label>Stop-loss %
            <input type="number" name="sl" min="0" step="0.1" [ngModel]="stopLossPct()" (ngModelChange)="stopLossPct.set($event)" />
          </label>
          <label>Take-profit %
            <input type="number" name="tp" min="0" step="0.1" [ngModel]="takeProfitPct()" (ngModelChange)="takeProfitPct.set($event)" />
          </label>
          <label>Trailing stop %
            <input type="number" name="ts" min="0" step="0.1" [ngModel]="trailingStopPct()" (ngModelChange)="trailingStopPct.set($event)" />
          </label>
          <label>Cooldown (seconds)
            <input type="number" name="cd" min="0" [ngModel]="cooldownSeconds()" (ngModelChange)="cooldownSeconds.set($event)" />
          </label>
        </div>
        <p class="muted small">0 disables a stop. Agents only manage positions they opened themselves.</p>
      </fieldset>

      @if (error(); as e) { <div class="neg small">{{ e }}</div> }

      <div class="actions">
        <button type="button" class="ghost" (click)="cancelled.emit()">Cancel</button>
        <button type="submit" class="primary" [disabled]="busy() || !name().trim() || !symbols().length">
          {{ busy() ? 'Saving…' : 'Save agent' }}
        </button>
      </div>
    </form>
  `,
  styles: `
    .form { display: flex; flex-direction: column; gap: 14px; }
    h3 { margin: 0; }
    label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--muted); }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 10px; }
    fieldset { border: 1px solid var(--line); border-radius: 8px; padding: 10px 12px; display: flex; flex-direction: column; gap: 10px; }
    legend { padding: 0 6px; color: var(--text); font-size: 13px; }
    .group { display: flex; flex-direction: column; gap: 4px; }
    .chips { display: flex; flex-wrap: wrap; gap: 6px; }
    .chip { font: 500 12px var(--mono); padding: 4px 8px; border-radius: 999px; }
    .chip.on { background: var(--accent); color: #0b0f14; border-color: var(--accent); }
    .actions { display: flex; justify-content: flex-end; gap: 8px; }
    .small { font-size: 12px; margin: 0; }
  `,
})
export class AgentFormComponent implements OnInit {
  private readonly api = inject(ApiService);

  readonly agent = input<AgentView | null>(null);
  readonly strategies = input<StrategyInfo[]>([]);
  readonly instruments = input<Instrument[]>([]);
  readonly saved = output<AgentView>();
  readonly cancelled = output<void>();

  protected readonly classes = ASSET_CLASSES;
  protected readonly name = signal('');
  protected readonly strategy = signal<StrategyType>('SMA_CROSSOVER');
  protected readonly params = signal<Record<string, number>>({});
  protected readonly symbols = signal<string[]>([]);
  protected readonly allocationPct = signal(10);
  protected readonly stopLossPct = signal(3);
  protected readonly takeProfitPct = signal(6);
  protected readonly trailingStopPct = signal(0);
  protected readonly maxOpenPositions = signal(3);
  protected readonly cooldownSeconds = signal(60);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly strategyInfo = computed(() => this.strategies().find(s => s.type === this.strategy()));
  protected readonly paramKeys = computed(() => Object.keys(this.params()));

  constructor() {
    // A new agent's parameter fields need the strategy defaults, which may arrive after the form opens.
    effect(() => {
      const info = this.strategyInfo();
      if (info && !this.agent() && Object.keys(untracked(this.params)).length === 0) {
        this.params.set({ ...info.defaultParams });
      }
    });
  }

  ngOnInit(): void {
    const a = this.agent();
    if (a) {
      this.name.set(a.name);
      this.strategy.set(a.strategy);
      this.params.set({ ...a.params });
      this.symbols.set([...a.symbols]);
      this.allocationPct.set(a.allocationPct);
      this.stopLossPct.set(a.stopLossPct);
      this.takeProfitPct.set(a.takeProfitPct);
      this.trailingStopPct.set(a.trailingStopPct);
      this.maxOpenPositions.set(a.maxOpenPositions);
      this.cooldownSeconds.set(a.cooldownSeconds);
    } else {
      this.onStrategy(this.strategy());
    }
  }

  protected byClass(c: string): Instrument[] {
    return this.instruments().filter(i => i.assetClass === c);
  }

  protected onStrategy(type: StrategyType): void {
    this.strategy.set(type);
    this.params.set({ ...(this.strategies().find(s => s.type === type)?.defaultParams ?? {}) });
  }

  protected setParam(key: string, value: number): void {
    this.params.update(p => ({ ...p, [key]: +value }));
  }

  protected toggle(symbol: string): void {
    this.symbols.update(s => (s.includes(symbol) ? s.filter(x => x !== symbol) : [...s, symbol]));
  }

  protected save(): void {
    const req: AgentRequest = {
      name: this.name().trim(),
      strategy: this.strategy(),
      accountId: this.agent()?.accountId ?? null,
      symbols: this.symbols(),
      params: this.params(),
      allocationPct: this.allocationPct(),
      stopLossPct: this.stopLossPct(),
      takeProfitPct: this.takeProfitPct(),
      trailingStopPct: this.trailingStopPct(),
      maxOpenPositions: this.maxOpenPositions(),
      cooldownSeconds: this.cooldownSeconds(),
    };
    const a = this.agent();
    this.busy.set(true);
    this.error.set(null);
    (a ? this.api.updateAgent(a.id, req) : this.api.createAgent(req)).subscribe({
      next: v => {
        this.busy.set(false);
        this.saved.emit(v);
      },
      error: e => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }
}
