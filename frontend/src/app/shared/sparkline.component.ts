import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-sparkline',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg viewBox="0 0 100 28" preserveAspectRatio="none" aria-hidden="true">
      @if (path()) {
        <path [attr.d]="path()" [class.up]="up()" [class.down]="!up()" />
      }
    </svg>
  `,
  styles: `
    :host { display: block; width: 100%; height: 28px; }
    svg { width: 100%; height: 100%; overflow: visible; }
    path { fill: none; stroke-width: 1.4; vector-effect: non-scaling-stroke; stroke-linejoin: round; }
    .up { stroke: var(--up); }
    .down { stroke: var(--down); }
  `,
})
export class SparklineComponent {
  readonly values = input<number[]>([]);

  readonly up = computed(() => {
    const v = this.values();
    return v.length < 2 || v[v.length - 1] >= v[0];
  });

  readonly path = computed(() => {
    const v = this.values();
    if (v.length < 2) {
      return '';
    }
    const min = Math.min(...v);
    const max = Math.max(...v);
    const span = max - min || 1;
    return v
      .map((y, i) => `${i === 0 ? 'M' : 'L'}${((i / (v.length - 1)) * 100).toFixed(2)},${(26 - ((y - min) / span) * 24).toFixed(2)}`)
      .join(' ');
  });
}
