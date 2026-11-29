import { ReactNode } from 'react';

// Бейджи источников и статусов — единый стиль с точкой-индикатором

const SOURCE_STYLES: Record<string, string> = {
  max: 'bg-violet-50 text-violet-700 ring-violet-200',
  phone: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  web_form: 'bg-blue-50 text-blue-700 ring-blue-200',
  email: 'bg-amber-50 text-amber-700 ring-amber-200',
};

const SOURCE_LABELS: Record<string, string> = {
  max: 'MAX',
  phone: 'Телефон',
  web_form: 'Сайт',
  email: 'Email',
};

const STATUS_STYLES: Record<string, string> = {
  new: 'bg-blue-50 text-blue-700 ring-blue-200',
  in_progress: 'bg-amber-50 text-amber-700 ring-amber-200',
  waiting: 'bg-violet-50 text-violet-700 ring-violet-200',
  done: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  rejected: 'bg-rose-50 text-rose-700 ring-rose-200',
};

const STATUS_LABELS: Record<string, string> = {
  new: 'Новая',
  in_progress: 'В работе',
  waiting: 'Ожидает',
  done: 'Выполнена',
  rejected: 'Отклонена',
};

const CATEGORY_LABELS: Record<string, string> = {
  plumbing: 'Сантехника',
  heating: 'Отопление',
  electricity: 'Электрика',
  elevator: 'Лифт',
  cleaning: 'Уборка',
  roof: 'Крыша',
  meter_reading: 'Показания',
  other: 'Другое',
};

const DELIVERY_STYLES: Record<string, string> = {
  success: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  error: 'bg-rose-50 text-rose-700 ring-rose-200',
  pending: 'bg-slate-100 text-slate-600 ring-slate-200',
};

function Pill({ className, children }: { className: string; children: ReactNode }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium ring-1 whitespace-nowrap ${className}`}
    >
      <span className="w-1.5 h-1.5 rounded-full bg-current" />
      {children}
    </span>
  );
}

export function SourceBadge({ source }: { source: string }) {
  return (
    <span
      className={`inline-flex items-center px-2.5 py-1 rounded-lg text-xs font-semibold ring-1 whitespace-nowrap ${
        SOURCE_STYLES[source] ?? 'bg-slate-100 text-slate-600 ring-slate-200'
      }`}
    >
      {SOURCE_LABELS[source] ?? source}
    </span>
  );
}

export function StatusBadge({ status }: { status: string }) {
  return <Pill className={STATUS_STYLES[status] ?? 'bg-slate-100 text-slate-600 ring-slate-200'}>
    {STATUS_LABELS[status] ?? status}
  </Pill>;
}

export function CategoryChip({ category }: { category: string | null }) {
  if (!category) return <span className="text-slate-300">—</span>;
  return (
    <span className="inline-flex items-center px-2.5 py-1 rounded-lg bg-slate-100 text-slate-600 text-xs font-medium whitespace-nowrap">
      {CATEGORY_LABELS[category] ?? category}
    </span>
  );
}

export function DeliveryBadge({ status, children }: { status: string; children?: ReactNode }) {
  return (
    <Pill className={DELIVERY_STYLES[status] ?? 'bg-slate-100 text-slate-600 ring-slate-200'}>
      {children ??
        (status === 'success' ? 'Успешно' : status === 'error' ? 'Ошибка' : 'В очереди')}
    </Pill>
  );
}

export function statusLabel(status: string) {
  return STATUS_LABELS[status] ?? status;
}

export function categoryLabel(category: string | null) {
  return category ? CATEGORY_LABELS[category] ?? category : '—';
}

export function sourceLabel(source: string) {
  return SOURCE_LABELS[source] ?? source;
}
