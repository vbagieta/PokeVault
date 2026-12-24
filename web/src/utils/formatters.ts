// 1:1 port of com.example.ui.util.Formatters & PolishPlurals

const POLISH_SHORT_MONTHS = [
  'sty', 'lut', 'mar', 'kwi', 'maj', 'cze',
  'lip', 'sie', 'wrz', 'paź', 'lis', 'gru',
];

function groupThousands(intStr: string): string {
  return intStr.replace(/\B(?=(\d{3})+(?!\d))/g, ' ');
}

export function formatTimestamp(millis: number): string {
  if (!millis || millis <= 0) return 'Brak synchronizacji';
  const d = new Date(millis);
  const dd = String(d.getDate()).padStart(2, '0');
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const yyyy = d.getFullYear();
  const hh = String(d.getHours()).padStart(2, '0');
  const min = String(d.getMinutes()).padStart(2, '0');
  return `${dd}.${mm}.${yyyy} · ${hh}:${min}`;
}

export function formatDateKeyShort(dateKey: string): string {
  const parts = dateKey.split('-');
  if (parts.length === 3) {
    const day = parseInt(parts[2], 10);
    const monthIdx = parseInt(parts[1], 10) - 1;
    if (!Number.isNaN(day) && monthIdx >= 0 && monthIdx < POLISH_SHORT_MONTHS.length) {
      return `${day} ${POLISH_SHORT_MONTHS[monthIdx]}`;
    }
    return `${parts[2]}.${parts[1]}`;
  }
  return dateKey;
}

export function formatDateKeyNatural(dateKey: string): string {
  const parts = dateKey.split('-');
  if (parts.length === 3) {
    const day = parseInt(parts[2], 10);
    const monthIdx = parseInt(parts[1], 10) - 1;
    const year = parts[0];
    if (!Number.isNaN(day) && monthIdx >= 0 && monthIdx < POLISH_SHORT_MONTHS.length) {
      return `${day} ${POLISH_SHORT_MONTHS[monthIdx]} ${year}`;
    }
  }
  return dateKey;
}

export function formatPlnNumberOnly(amount: number): string {
  const safe = Number.isFinite(amount) ? amount : 0;
  const neg = safe < 0;
  const fixed = Math.abs(safe).toFixed(2);
  const [intPart, decPart] = fixed.split('.');
  return `${neg ? '-' : ''}${groupThousands(intPart)},${decPart}`;
}

export function formatPln(amount: number): string {
  return `${formatPlnNumberOnly(amount)} zł`;
}

export function formatEur(amount: number): string {
  return `${formatPlnNumberOnly(amount)} €`;
}

export function formatGroupedInt(value: number): string {
  return groupThousands(String(Math.trunc(value)));
}

export function formatBytesMb(bytes: number): string {
  if (!bytes || bytes <= 0) return '—';
  const mb = bytes / (1024 * 1024);
  const formatted = mb >= 100 ? mb.toFixed(0) : mb.toFixed(1);
  return `${formatted.replace('.', ',')} MB`;
}

export function pluralForm(count: number, one: string, few: string, many: string): string {
  const abs = Math.abs(count);
  const mod10 = abs % 10;
  const mod100 = abs % 100;
  if (abs === 1) return one;
  if (mod10 >= 2 && mod10 <= 4 && !(mod100 >= 12 && mod100 <= 14)) return few;
  return many;
}

export const PolishPlurals = {
  sets: (count: number) => `${count} ${pluralForm(count, 'set', 'sety', 'setów')}`,
  cards: (count: number) => `${count} ${pluralForm(count, 'karta', 'karty', 'kart')}`,
  products: (count: number) => `${count} ${pluralForm(count, 'produkt', 'produkty', 'produktów')}`,
};
