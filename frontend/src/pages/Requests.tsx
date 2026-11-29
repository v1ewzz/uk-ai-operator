import { useCallback, useEffect, useState } from 'react';
import { api, downloadFile } from '../api';
import { Paged, RequestResponse, StatusHistoryRow } from '../types';
import {
  CategoryChip, SourceBadge, StatusBadge, categoryLabel, statusLabel,
} from '../components/Badges';
import PageHeader from '../components/PageHeader';

const STATUSES = ['new', 'in_progress', 'waiting', 'done', 'rejected'];
const CATEGORIES = ['plumbing', 'heating', 'electricity', 'elevator', 'cleaning', 'roof', 'meter_reading', 'other'];

function fmtDate(iso: string) {
  return new Date(iso).toLocaleString('ru-RU', { dateStyle: 'short', timeStyle: 'short' });
}

function displayNumber(seq: number) {
  return '#' + String(seq).padStart(6, '0');
}

export default function Requests() {
  const [data, setData] = useState<Paged<RequestResponse> | null>(null);
  const [source, setSource] = useState('');
  const [status, setStatus] = useState('');
  const [category, setCategory] = useState('');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<RequestResponse | null>(null);
  const [history, setHistory] = useState<StatusHistoryRow[]>([]);
  const [comment, setComment] = useState('');
  const [error, setError] = useState<string | null>(null);
  const size = 15;

  const load = useCallback(async () => {
    try {
      const params = new URLSearchParams({ page: String(page), size: String(size) });
      if (source) params.set('source', source);
      if (status) params.set('status', status);
      if (category) params.set('category', category);
      if (q) params.set('q', q);
      setData(await api.get<Paged<RequestResponse>>(`/api/v1/requests?${params.toString()}`));
      setError(null);
    } catch (e: any) {
      setError(e.message);
    }
  }, [source, status, category, q, page]);

  useEffect(() => {
    load();
  }, [load]);

  const openDetail = async (row: RequestResponse) => {
    setSelected(row);
    setComment('');
    const detail = await api.get<{ request: RequestResponse; history: StatusHistoryRow[] }>(
      `/api/v1/requests/${row.external_request_id}`);
    setSelected(detail.request);
    setHistory(detail.history);
  };

  const changeStatus = async (newStatus: string) => {
    if (!selected) return;
    try {
      const updated = await api.patch<RequestResponse>(
        `/api/v1/requests/${selected.external_request_id}/status`,
        { status: newStatus, comment, actor: 'диспетчер' });
      setSelected(updated);
      setComment('');
      await load();
    } catch (e: any) {
      setError(e.message);
    }
  };

  return (
    <div className="page max-w-7xl">
      <PageHeader title="Журнал заявок" subtitle="Все обращения жителей из подключённых каналов — в одном журнале">
        <button
          className="btn-primary"
          onClick={() => {
            const params = new URLSearchParams();
            if (source) params.set('source', source);
            if (status) params.set('status', status);
            if (category) params.set('category', category);
            if (q) params.set('q', q);
            downloadFile(`/api/v1/requests/export.xlsx?${params.toString()}`, 'requests_export.xlsx');
          }}
        >
          ⬇ Экспорт в Excel
        </button>
      </PageHeader>

      <div className="card p-3 flex items-center gap-2 sm:gap-3 flex-wrap">
        <input
          className="input sm:max-w-xs flex-1 sm:flex-none"
          placeholder="Поиск по адресу, № заявки…"
          value={q}
          onChange={(e) => { setQ(e.target.value); setPage(0); }}
        />
        <select className="select flex-1 sm:flex-none" value={source} onChange={(e) => { setSource(e.target.value); setPage(0); }}>
          <option value="">Все источники</option>
          <option value="max">MAX</option>
          <option value="phone">Телефония</option>
          <option value="web_form">Сайт</option>
          <option value="email">Email</option>
        </select>
        <select className="select flex-1 sm:flex-none" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
          <option value="">Все статусы</option>
          {STATUSES.map((s) => <option key={s} value={s}>{statusLabel(s)}</option>)}
        </select>
        <select className="select flex-1 sm:flex-none" value={category} onChange={(e) => { setCategory(e.target.value); setPage(0); }}>
          <option value="">Все категории</option>
          {CATEGORIES.map((c) => <option key={c} value={c}>{categoryLabel(c)}</option>)}
        </select>
      </div>

      {error && <div className="text-sm text-rose-600">{error}</div>}

      <div className="table-wrap">
        <table className="w-full text-sm min-w-[760px]">
          <thead className="bg-slate-50/80 text-slate-500">
            <tr>
              <th className="text-left px-4 py-3 font-medium">№</th>
              <th className="text-left px-4 py-3 font-medium">Дата поступления</th>
              <th className="text-left px-4 py-3 font-medium">Источник</th>
              <th className="text-left px-4 py-3 font-medium">Адрес</th>
              <th className="text-left px-4 py-3 font-medium">Категория</th>
              <th className="text-left px-4 py-3 font-medium">Статус</th>
              <th className="text-left px-4 py-3 font-medium">Исполнитель</th>
            </tr>
          </thead>
          <tbody>
            {data?.items.map((row) => (
              <tr
                key={row.external_request_id}
                className="border-t border-slate-100 cursor-pointer hover:bg-accent-soft/50 transition-colors"
                onClick={() => openDetail(row)}
              >
                <td className="px-4 py-3 font-semibold text-slate-800">{displayNumber(row.display_number)}</td>
                <td className="px-4 py-3 text-slate-500 whitespace-nowrap">{fmtDate(row.created_at)}</td>
                <td className="px-4 py-3"><SourceBadge source={row.source} /></td>
                <td className="px-4 py-3 max-w-[260px] truncate" title={row.property.address ?? ''}>
                  {row.property.address ?? '—'}
                  {row.property.apartment && row.property.apartment !== '-' ? `, кв. ${row.property.apartment}` : ''}
                </td>
                <td className="px-4 py-3"><CategoryChip category={row.category} /></td>
                <td className="px-4 py-3"><StatusBadge status={row.status} /></td>
                <td className="px-4 py-3 text-slate-500">{row.assignee ?? '—'}</td>
              </tr>
            ))}
            {data?.items.length === 0 && (
              <tr>
                <td colSpan={7} className="px-4 py-12 text-center text-slate-400">
                  <div className="text-3xl mb-2">📭</div>
                  Заявок нет. Создайте их через симулятор MAX или тестовый звонок.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      <div className="flex items-center justify-between text-sm text-slate-500">
        <div>Всего {data?.total ?? 0}</div>
        <div className="flex items-center gap-2">
          <button className="btn-ghost !py-1.5 !px-3" disabled={page === 0} onClick={() => setPage(page - 1)}>←</button>
          <span>стр. {page + 1}</span>
          <button className="btn-ghost !py-1.5 !px-3" disabled={data ? (page + 1) * size >= data.total : true}
                  onClick={() => setPage(page + 1)}>→</button>
        </div>
      </div>

      {/* Детальная карточка заявки: на мобильных во всю ширину */}
      {selected && (
        <div className="fixed inset-0 bg-navy-950/50 backdrop-blur-[2px] z-40" onClick={() => setSelected(null)}>
          <div
            className="absolute right-0 top-0 h-full w-full sm:w-[480px] bg-white shadow-pop overflow-y-auto
              rounded-l-2xl sm:rounded-l-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="p-5 sm:p-6 space-y-5">
              <div className="flex items-center justify-between">
                <div>
                  <div className="text-lg font-bold tracking-tight">{displayNumber(selected.display_number)}</div>
                  <div className="text-[11px] text-slate-400 font-mono">{selected.external_request_id}</div>
                </div>
                <button className="btn-ghost !py-1.5 !px-3" onClick={() => setSelected(null)}>✕</button>
              </div>

              <div className="grid grid-cols-2 gap-3 text-sm">
                <Field label="Источник"><SourceBadge source={selected.source} /></Field>
                <Field label="Статус"><StatusBadge status={selected.status} /></Field>
                <Field label="Категория"><CategoryChip category={selected.category} /></Field>
                <Field label="Приоритет">{selected.priority}</Field>
                <div className="col-span-2">
                  <Field label="Адрес">
                    {selected.property.address ?? '—'}
                    {selected.property.apartment && selected.property.apartment !== '-'
                      ? `, кв. ${selected.property.apartment}` : ''}
                  </Field>
                </div>
                <div className="col-span-2">
                  <Field label="Описание">{selected.description ?? '—'}</Field>
                </div>
                <Field label="Житель">{selected.resident.name ?? '—'}</Field>
                <Field label="Телефон">{selected.resident.phone ?? '—'}</Field>
                <div className="col-span-2">
                  <Field label="Исполнитель">{selected.assignee ?? '—'}</Field>
                </div>
              </div>

              {selected.transcript && (
                <div>
                  <SectionTitle>Расшифровка диалога</SectionTitle>
                  <pre className="bg-slate-50 rounded-xl p-3 text-xs whitespace-pre-wrap max-h-48 overflow-y-auto border border-slate-100">
                    {selected.transcript}
                  </pre>
                </div>
              )}

              <div className="border-t border-slate-100 pt-4">
                <SectionTitle>Изменить статус</SectionTitle>
                <div className="flex flex-wrap gap-2">
                  {STATUSES.filter((s) => s !== selected.status).map((s) => (
                    <button key={s} className="btn-ghost !py-1.5 text-xs" onClick={() => changeStatus(s)}>
                      → {statusLabel(s)}
                    </button>
                  ))}
                </div>
                <input
                  className="input mt-2"
                  placeholder="Комментарий к смене статуса (необязательно)"
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                />
              </div>

              <div className="border-t border-slate-100 pt-4">
                <SectionTitle>История статусов</SectionTitle>
                <div className="relative ml-2 border-l-2 border-slate-100 space-y-4 pl-5">
                  {history.map((h, i) => (
                    <div key={i} className="relative">
                      <span className="absolute -left-[26px] top-1 w-2.5 h-2.5 rounded-full bg-accent ring-4 ring-accent/10" />
                      <div className="flex items-center gap-2 flex-wrap">
                        <StatusBadge status={h.status} />
                        <span className="text-xs text-slate-400">
                          {fmtDate(h.created_at)} · {h.actor ?? '—'}
                        </span>
                      </div>
                      {h.comment && <div className="text-xs text-slate-500 mt-1">{h.comment}</div>}
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function Field({ label, children }: { label: string; children: any }) {
  return (
    <div>
      <div className="text-[11px] uppercase tracking-wide text-slate-400">{label}</div>
      <div className="mt-1 text-slate-700">{children}</div>
    </div>
  );
}

function SectionTitle({ children }: { children: any }) {
  return <div className="text-sm font-semibold text-slate-900 mb-2">{children}</div>;
}
