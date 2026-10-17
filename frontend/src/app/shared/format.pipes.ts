import { Pipe, PipeTransform } from '@angular/core';

/** Formats a price with precision suited to its magnitude (BTC 2 dp, FX 4–5 dp, JPY/HUF 6–7 dp). */
@Pipe({ name: 'price' })
export class PricePipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    if (value == null || isNaN(value)) {
      return '—';
    }
    const abs = Math.abs(value);
    const digits = abs >= 100 ? 2 : abs >= 1 ? 4 : abs >= 0.01 ? 5 : 7;
    return value.toLocaleString('en-US', { minimumFractionDigits: digits, maximumFractionDigits: digits });
  }
}

/** Money with thousands separators and 2 decimals; optional explicit sign for P&L. */
@Pipe({ name: 'money' })
export class MoneyPipe implements PipeTransform {
  transform(value: number | null | undefined, signed = false): string {
    if (value == null || isNaN(value)) {
      return '—';
    }
    const s = Math.abs(value).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    if (!signed) {
      return (value < 0 ? '-' : '') + s;
    }
    return (value > 0 ? '+' : value < 0 ? '−' : '') + s;
  }
}

/** Percentage with sign. */
@Pipe({ name: 'pct' })
export class PctPipe implements PipeTransform {
  transform(value: number | null | undefined, digits = 2): string {
    if (value == null || isNaN(value)) {
      return '—';
    }
    return (value > 0 ? '+' : value < 0 ? '−' : '') + Math.abs(value).toFixed(digits) + '%';
  }
}

/** Quantity without trailing zeros (up to 6 decimals). */
@Pipe({ name: 'qty' })
export class QtyPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    if (value == null || isNaN(value)) {
      return '—';
    }
    return value.toLocaleString('en-US', { maximumFractionDigits: 6 });
  }
}

/** "12s ago" style relative time. */
@Pipe({ name: 'ago', pure: false })
export class AgoPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    if (!value) {
      return '—';
    }
    const s = Math.max(0, Math.round((Date.now() - new Date(value).getTime()) / 1000));
    if (s < 60) return `${s}s ago`;
    if (s < 3600) return `${Math.floor(s / 60)}m ago`;
    if (s < 86400) return `${Math.floor(s / 3600)}h ago`;
    return `${Math.floor(s / 86400)}d ago`;
  }
}
