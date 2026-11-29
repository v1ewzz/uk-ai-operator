// Общие форматтеры интерфейса

export function fmtDate(iso: string | null) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('ru-RU', { dateStyle: 'short', timeStyle: 'short' });
}

/** Номер заявки для журнала: 1257 → #001257 */
export function displayNumber(seq: number) {
  return '#' + String(seq).padStart(6, '0');
}
