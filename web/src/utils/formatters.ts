import type { DisplayCurrency, ItemPriceTrend } from '../domain/types';

let currentCurrency: DisplayCurrency = 'PLN';
let currentEurRate = 4.30;

export function setFormatterConfig(currency: DisplayCurrency, eurPlnRate: number) {
  currentCurrency = currency;
  currentEurRate = eurPlnRate > 0 ? eurPlnRate : 4.30;
}

const intFmt = new Intl.NumberFormat('pl-PL', { maximumFractionDigits: 0 });
const decFmt = new Intl.NumberFormat('pl-PL', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const pct0Fmt = new Intl.NumberFormat('pl-PL', { minimumFractionDigits: 0, maximumFractionDigits: 0 });
const pct1Fmt = new Intl.NumberFormat('pl-PL', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const rate4Fmt = new Intl.NumberFormat('pl-PL', { minimumFractionDigits: 4, maximumFractionDigits: 4 });

const PL_MONTHS = ['sty', 'lut', 'mar', 'kwi', 'maj', 'cze', 'lip', 'sie', 'wrz', 'paź', 'lis', 'gru'];

export function formatInt(v: number): string {
  return intFmt.format(Math.round(v));
}

export function formatRate4Pln(rate: number): string {
  return `${rate4Fmt.format(rate)} zł`;
}

export function currencySuffix(): string {
  return currentCurrency === 'EUR' ? ' €' : ' zł';
}

export function formatPriceNumber(amountPln: number): string {
  const val = currentCurrency === 'EUR' && currentEurRate > 0 ? amountPln / currentEurRate : amountPln;
  return decFmt.format(val);
}

export function formatPrice(amountPln: number): string {
  return `${formatPriceNumber(amountPln)}${currencySuffix()}`;
}

export function formatEur(amountEur: number): string {
  return `${decFmt.format(amountEur)} €`;
}

export function formatDateKeyShort(dateKey: string): string {
  const parts = dateKey.split('-');
  if (parts.length !== 3) return dateKey;
  const day = Number.parseInt(parts[2], 10);
  const m = Number.parseInt(parts[1], 10) - 1;
  return PL_MONTHS[m] ? `${day} ${PL_MONTHS[m]}` : `${parts[2]}.${parts[1]}`;
}

export function formatDateKeyNatural(dateKey: string): string {
  const parts = dateKey.split('-');
  if (parts.length !== 3) return dateKey;
  const day = Number.parseInt(parts[2], 10);
  const m = Number.parseInt(parts[1], 10) - 1;
  return PL_MONTHS[m] ? `${day} ${PL_MONTHS[m]} ${parts[0]}` : dateKey;
}

export function formatTimestamp(ms: number): string {
  if (!ms || ms <= 0) return 'Brak synchronizacji';
  const d = new Date(ms);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getDate())}.${pad(d.getMonth() + 1)}.${d.getFullYear()} · ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
}

export function formatTrendBadge(trend?: ItemPriceTrend | null): { text: string; colorClass: string } | null {
  if (!trend) return null;
  if (Math.abs(trend.deltaPln) < 0.005 || Math.abs(trend.deltaPercent) < 0.05) return null;
  const sign = trend.deltaPercent > 0 ? '+' : '';
  const fmt = Math.abs(trend.deltaPercent) >= 10 ? pct0Fmt : pct1Fmt;
  return {
    text: `${sign}${fmt.format(trend.deltaPercent)}%`,
    colorClass: trend.deltaPercent > 0 ? 'profit-text' : 'loss-text',
  };
}
