import { useCallback, useEffect, useState } from 'react';
import { api } from '../api';
import { DeliveryRow, DeliverySummary } from '../types';
import { DeliveryBadge, SourceBadge } from '../components/Badges';
import PageHeader from '../components/PageHeader';

function fmtDate(iso: string | null) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('ru-RU', { dateStyle: 'short', timeStyle: 'short' });
}

export default function Deliveries() {
  const [tab, setTab] = useState<'all' | 'success' | 'error' | 'pending'>('all');
  const [rows, setRows] = useState<DeliveryRow[]>([]);
  const [summary, setSummary] = useState<DeliverySummary | null>(null);
  const [page, setPage] = useState(0);
  const [total, setTotal] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const size = 15;

  const load = useCallback(async () => {
    try {
      const status = tab === 'all' ? '' : tab;
      const data = await api.get<{ items: DeliveryRow[]; total: number }>(
        `/api/v1/deliveries?status=${status}&page=${page}&size=${size}`);
      setRows(data.items);
      setTotal(data.total);
      setSummary(await api.get<DeliverySummary>('/api/v1/deliveries/summary'));
      setError(null);
    } catch (e: any) {
      setError(e.message);
    }
  }, [tab, page]);

  useEffect(() => {
    load();
  }, [load]);

  const retry = async (id: number) => {
    try {
      await api.post(`/api/v1/deliveries/${id}/retry`);
      await load();
    } catch (e: any) {
      setError(e.message);
    }
  };

  const tabs: { key: typeof tab; label: string; count?: number; dot?: string }[] = [
    { key: 'all', label: 'Все события', count: summary?.all },
    { key: 'success', label: 'Успешно', count: summary?.success, dot: 'bg-emerald-500' },
    { key: 'error', label: 'Ошибки', count: summary?.error, dot: 'bg-rose-500' },
    { key: 'pending', label: 'В очереди', count: summary?.pending, dot: 'bg-slate-400' },
  ];

  return (
    <div className="page">
      <PageHeader
        title="Журнал доставок"
        subtitle="Интеграционный слой: передача заявок в назначение, ошибки и повторы"
      />

      <div className="flex items-center gap-1 border-b border-slate-200 overflow-x-auto">
        {tabs.map((t) => (
          <button
            key={t.key}
            onClick={() => { setTab(t.key); setPage(0); }}
            className={`pb-2.5 px-3 text-sm whitespace-nowrap -mb-px border-b-2 transition-colors ${
              tab === t.key
                ? 'border-accent text-accent font-medium'
                : 'border-transparent text-slate-500 hover:text-slate-700'
            }`}
          >
            <span className={`inline-block w-1.5 h-1.5 rounded-full mr-1.5 ${t.dot ?? 'bg-accent'}`} />
            {t.label}
            {t.count !== undefined && <span className="ml-1.5 text-xs text-slate-400">· {t.count}</span>}
          </button>
        ))}
      </div>

      {error && <div className="text-sm text-rose-600">{error}</div>}

      <div className="table-wrap">
        <table className="w-full text-sm min-w-[720px]">
          <thead className="bg-slate-50/80 text-slate-500">
            <tr>
              <th className="text-left px-4 py-3 font-medium">Дата и время</th>
              <th className="text-left px-4 py-3 font-medium">Канал</th>
              <th className="text-left px-4 py-3 font-medium">Заявка</th>
              <th className="text-left px-4 py-3 font-medium">Получатель</th>
              <th className="text-left px-4 py-3 font-medium">Статус</th>
              <th className="text-left px-4 py-3 font-medium">Ошибка</th>
              <th className="text-left px-4 py-3 font-medium">Действия</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.id} className="border-t border-slate-100 hover:bg-slate-50/60 transition-colors">
                <td className="px-4 py-3 text-slate-500 whitespace-nowrap">{fmtDate(row.created_at)}</td>
                <td className="px-4 py-3">{row.request_source && <SourceBadge source={row.request_source} />}</td>
                <td className="px-4 py-3 font-semibold">#{String(row.request_seq).padStart(6, '0')}</td>
                <td className="px-4 py-3">
                  <span className="inline-flex items-center gap-1.5 text-slate-700">
                    {row.destination === 'database' ? '🗄' : row.destination === 'excel' ? '📊' : '🏦'} {row.destination}
                  </span>
                </td>
                <td className="px-4 py-3"><DeliveryBadge status={row.status} /></td>
                <td className="px-4 py-3 text-rose-600 text-xs max-w-[240px]">{row.error_text ?? '—'}</td>
                <td className="px-4 py-3">
                  {(row.status === 'error' || row.status === 'pending') && (
                    <button className="btn-ghost !py-1.5 !px-3 text-xs" onClick={() => retry(row.id)}>
                      Повторить
                    </button>
                  )}
                </td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr>
                <td colSpan={7} className="px-4 py-12 text-center text-slate-400">
                  <div className="text-3xl mb-2">📦</div>
                  Событий нет
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      <div className="flex items-center justify-between text-sm text-slate-500">
        <div>Показано {rows.length} из {total}</div>
        <div className="flex items-center gap-2">
          <button className="btn-ghost !py-1.5 !px-3" disabled={page === 0} onClick={() => setPage(page - 1)}>←</button>
          <span>стр. {page + 1}</span>
          <button className="btn-ghost !py-1.5 !px-3" disabled={(page + 1) * size >= total}
                  onClick={() => setPage(page + 1)}>→</button>
        </div>
      </div>
    </div>
  );
}
