import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Candle, Side } from '../core/models';
import { PricePipe } from './format.pipes';

export interface TradeMarker {
  time: number;
  side: Side;
  price: number;
}

interface Bar {
  x: number;
  w: number;
  wickTop: number;
  wickBottom: number;
  bodyTop: number;
  bodyHeight: number;
  up: boolean;
}

const W = 800;
const H = 300;
const PAD_RIGHT = 70;
const PAD_Y = 12;

/** Lightweight SVG candlestick chart with buy/sell markers — no charting dependency. */
@Component({
  selector: 'app-candle-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PricePipe],
  template: `
    @if (bars().length > 1) {
      <svg [attr.viewBox]="'0 0 ' + width + ' ' + height" preserveAspectRatio="none" role="img" aria-label="Price chart">
        @for (g of grid(); track $index) {
          <line class="grid" x1="0" [attr.x2]="width - padRight" [attr.y1]="g.y" [attr.y2]="g.y" />
          <text class="axis" [attr.x]="width - padRight + 6" [attr.y]="g.y + 4">{{ g.price | price }}</text>
        }
        @for (b of bars(); track $index) {
          <line [class.up]="b.up" [class.down]="!b.up" class="wick"
                [attr.x1]="b.x + b.w / 2" [attr.x2]="b.x + b.w / 2" [attr.y1]="b.wickTop" [attr.y2]="b.wickBottom" />
          <rect [class.up]="b.up" [class.down]="!b.up" [attr.x]="b.x" [attr.y]="b.bodyTop" [attr.width]="b.w" [attr.height]="b.bodyHeight" />
        }
        @for (m of markerPoints(); track $index) {
          <path [class]="m.side === 'BUY' ? 'marker buy' : 'marker sell'"
                [attr.d]="m.side === 'BUY'
                  ? 'M' + m.x + ',' + (m.y + 6) + ' l-6,10 l12,0 z'
                  : 'M' + m.x + ',' + (m.y - 6) + ' l-6,-10 l12,0 z'" />
        }
        <line class="last" x1="0" [attr.x2]="width - padRight" [attr.y1]="lastY()" [attr.y2]="lastY()" />
      </svg>
    } @else {
      <div class="empty">Collecting price history…</div>
    }
  `,
  styles: `
    :host { display: block; width: 100%; }
    svg { width: 100%; height: 300px; display: block; }
    .grid { stroke: var(--line); stroke-width: 1; vector-effect: non-scaling-stroke; }
    .axis { fill: var(--muted); font: 11px var(--mono); }
    .wick { stroke-width: 1; vector-effect: non-scaling-stroke; }
    rect.up { fill: var(--up); } rect.down { fill: var(--down); }
    line.up { stroke: var(--up); } line.down { stroke: var(--down); }
    .last { stroke: var(--accent); stroke-dasharray: 4 4; stroke-width: 1; vector-effect: non-scaling-stroke; }
    .marker.buy { fill: var(--up); stroke: #0b0f14; stroke-width: 1; }
    .marker.sell { fill: var(--down); stroke: #0b0f14; stroke-width: 1; }
    .empty { height: 300px; display: grid; place-items: center; color: var(--muted); }
  `,
})
export class CandleChartComponent {
  readonly candles = input<Candle[]>([]);
  readonly markers = input<TradeMarker[]>([]);
  readonly maxBars = input(120);

  protected readonly width = W;
  protected readonly height = H;
  protected readonly padRight = PAD_RIGHT;

  private readonly visible = computed(() => this.candles().slice(-this.maxBars()));

  private readonly range = computed(() => {
    const c = this.visible();
    let lo = Math.min(...c.map(x => x.low));
    let hi = Math.max(...c.map(x => x.high));
    if (!isFinite(lo) || !isFinite(hi)) {
      return { lo: 0, hi: 1 };
    }
    if (hi === lo) {
      hi += hi * 0.001 || 1;
      lo -= lo * 0.001 || 1;
    }
    return { lo, hi };
  });

  private y(price: number): number {
    const { lo, hi } = this.range();
    return PAD_Y + (1 - (price - lo) / (hi - lo)) * (H - 2 * PAD_Y);
  }

  readonly bars = computed<Bar[]>(() => {
    const c = this.visible();
    const step = (W - PAD_RIGHT) / Math.max(c.length, 1);
    const w = Math.max(step * 0.65, 1);
    return c.map((k, i) => {
      const top = this.y(Math.max(k.open, k.close));
      const bottom = this.y(Math.min(k.open, k.close));
      return {
        x: i * step + (step - w) / 2,
        w,
        wickTop: this.y(k.high),
        wickBottom: this.y(k.low),
        bodyTop: top,
        bodyHeight: Math.max(bottom - top, 1),
        up: k.close >= k.open,
      };
    });
  });

  readonly grid = computed(() => {
    const { lo, hi } = this.range();
    return [0, 0.25, 0.5, 0.75, 1].map(f => {
      const price = lo + (hi - lo) * f;
      return { price, y: this.y(price) };
    });
  });

  readonly lastY = computed(() => {
    const c = this.visible();
    return c.length ? this.y(c[c.length - 1].close) : 0;
  });

  readonly markerPoints = computed(() => {
    const c = this.visible();
    if (c.length < 2) {
      return [];
    }
    const interval = c[1].time - c[0].time;
    const step = (W - PAD_RIGHT) / c.length;
    const first = c[0].time;
    return this.markers()
      .filter(m => m.time >= first && m.time < c[c.length - 1].time + interval)
      .map(m => {
        const idx = Math.min(c.length - 1, Math.floor((m.time - first) / interval));
        return { x: idx * step + step / 2, y: this.y(m.price), side: m.side };
      });
  });
}
