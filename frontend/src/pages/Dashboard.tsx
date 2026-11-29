import { useEffect, useState } from 'react';
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts';
import { api } from '../api';
import { StatsOverview } from '../types';
import PageHeader from '../components/PageHeader';

const SOURCE_COLORS: Record<string, string> = {
  max: '#8B5CF6',
  phone: '#10B981',
  web_form: '#3B82F6',
  email: '#F59E0B',
};

const SOURCE_ICONS: Record<string, string> = {
  max: '💬',
  phone: '📞',
  web_form: '🌐',
  email: '✉️',
};

const SOURCE_CARDS: { source: string; label: string }[] = [
  { source: 'max', label: 'Заявок из MAX' },
  { source: 'phone', label: 'Заявок с телефонии' },
  { source: 'web_form', label: 'Заявок с сайта' },
  { source: 'email', label: 'Заявок из Email' },
];

export default function Dashboard() {
  const [days, setDays] = useState(30);
  const [data, setData] = useState<StatsOverview | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api
      .get<StatsOverview>(`/api/v1/stats/overview?days=${days}`)
      .then(setData)
      .catch((e) => setError(e.message));
  }, [days]);

  if (error) return <div className="text-rose-600 text-sm">{error}</div>;
  if (!data) return <div className="text-slate-400 text-sm">Загрузка…</div>;

  const pieData = data.by_source.map((s) => ({
    name: s.label,
    value: s.count,
    source: s.source,
  }));

  return (
    <div className="page">
      <PageHeader title="Обзор подключённых каналов" subtitle="Приём обращений жителей круглосуточно, без минимального договора">
        <select
          className="select w-auto"
          value={days}
          onChange={(e) => setDays(Number(e.target.value))}
        >
          <option value={7}>Последние 7 дней</option>
          <option value={30}>Последние 30 дней</option>
          <option value={90}>Последние 90 дней</option>
        </select>
      </PageHeader>

      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        {SOURCE_CARDS.map(({ source, label }) => {
          const item = data.by_source.find((s) => s.source === source);
          const color = SOURCE_COLORS[source];
          return (
            <div key={source} className="card p-4 sm:p-5 transition-shadow hover:shadow-pop">
              <div
                className="w-10 h-10 sm:w-11 sm:h-11 rounded-xl flex items-center justify-center text-lg mb-3"
                style={{ background: color + '14', boxShadow: `inset 0 0 0 1px ${color}30` }}
              >
                {SOURCE_ICONS[source]}
              </div>
              <div className="text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">
                {item?.count ?? 0}
              </div>
              <div className="text-xs sm:text-sm text-slate-500 mt-1">{label}</div>
              {item && (
                <div
                  className={`inline-flex items-center gap-1 mt-2.5 px-2 py-0.5 rounded-full text-[11px] font-medium ${
                    item.delta_percent >= 0
                      ? 'bg-emerald-50 text-emerald-600'
                      : 'bg-rose-50 text-rose-600'
                  }`}
                >
                  {item.delta_percent >= 0 ? '▲' : '▼'} {Math.abs(item.delta_percent).toFixed(0)}%
                </div>
              )}
            </div>
          );
        })}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="card p-5">
          <h2 className="font-semibold text-slate-900 mb-4">Статус каналов</h2>
          <div className="space-y-1">
            {data.channels.map((ch) => (
              <div
                key={ch.source}
                className="flex items-center justify-between rounded-xl px-2 py-2.5 hover:bg-slate-50 transition"
              >
                <div className="flex items-center gap-3 min-w-0">
                  <span
                    className="w-9 h-9 rounded-xl flex items-center justify-center shrink-0"
                    style={{
                      background: (SOURCE_COLORS[ch.source] ?? '#94A3B8') + '14',
                    }}
                  >
                    {SOURCE_ICONS[ch.source] ?? '📨'}
                  </span>
                  <div className="min-w-0">
                    <div className="text-sm font-medium text-slate-800">{ch.label}</div>
                    <div className="text-xs text-slate-400 truncate">назначение: {ch.destination}</div>
                  </div>
                </div>
                <span
                  className={`text-xs font-medium whitespace-nowrap ${
                    ch.enabled ? 'text-emerald-600' : 'text-slate-400'
                  }`}
                >
                  ● {ch.status_text}
                </span>
              </div>
            ))}
          </div>
          <div className="mt-4 pt-4 border-t border-slate-100 grid grid-cols-1 sm:grid-cols-3 gap-2 text-xs text-slate-500">
            <div>
              Канал MAX: <b className="text-slate-700">{data.max_mode}</b>
            </div>
            <div>
              Языковая модель: <b className="text-slate-700">{data.llm_provider}</b>
            </div>
            <div>
              Речь (STT/TTS): <b className="text-slate-700">{data.speech_provider}</b>
            </div>
          </div>
        </div>

        <div className="card p-5">
          <h2 className="font-semibold text-slate-900 mb-2">Распределение по источникам</h2>
          {data.by_source.length === 0 ? (
            <div className="h-56 flex items-center justify-center text-slate-300 text-sm">
              Пока нет заявок за период
            </div>
          ) : (
            <>
              {/* Подпись по центру кольца — absolute внутри контейнера,
                  не наезжает на легенду (легенда вынесена вниз) */}
              <div className="relative h-52 sm:h-60">
                <ResponsiveContainer>
                  <PieChart>
                    <Pie
                      data={pieData}
                      dataKey="value"
                      nameKey="name"
                      innerRadius="64%"
                      outerRadius="92%"
                      paddingAngle={3}
                      cornerRadius={6}
                      stroke="none"
                    >
                      {data.by_source.map((s) => (
                        <Cell key={s.source} fill={SOURCE_COLORS[s.source] ?? '#94A3B8'} />
                      ))}
                    </Pie>
                    <Tooltip />
                  </PieChart>
                </ResponsiveContainer>
                <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                  <div className="text-center">
                    <div className="text-3xl font-bold tracking-tight text-slate-900">
                      {data.total}
                    </div>
                    <div className="text-xs text-slate-400">заявок</div>
                  </div>
                </div>
              </div>
              <div className="flex flex-wrap gap-x-4 gap-y-1.5 justify-center mt-3 pt-3 border-t border-slate-100">
                {data.by_source.map((s) => (
                  <div key={s.source} className="flex items-center gap-1.5 text-xs text-slate-600">
                    <span
                      className="w-2 h-2 rounded-full"
                      style={{ background: SOURCE_COLORS[s.source] ?? '#94A3B8' }}
                    />
                    {s.label}
                    <span className="font-semibold text-slate-800">{s.count}</span>
                    <span className="text-slate-400">
                      {data.total > 0 ? Math.round((s.count / data.total) * 100) : 0}%
                    </span>
                  </div>
                ))}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
