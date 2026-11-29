import { useEffect, useState } from 'react';
import { api } from '../api';
import { RoutingFieldRule, RoutingRule } from '../types';
import { SourceBadge, sourceLabel } from '../components/Badges';
import PageHeader from '../components/PageHeader';

const DESTINATIONS = [
  { key: 'database', label: '🗄 База данных' },
  { key: 'excel', label: '📊 Excel' },
  { key: 'crm', label: '🏦 CRM' },
];

export default function Routing() {
  const [rules, setRules] = useState<RoutingRule[]>([]);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api.get<RoutingRule[]>('/api/v1/routing')
      .then(setRules)
      .catch((e) => setError(e.message));
  }, []);

  const updateLocal = (source: string, patch: Partial<RoutingRule>) => {
    setRules((prev) => prev.map((r) => (r.source === source ? { ...r, ...patch } : r)));
    setSaved(false);
  };

  const toggleRequired = (rule: RoutingRule, from: string) => {
    const fields = parseMapping(rule).map((f) =>
      f.from === from ? { ...f, required: !f.required } : f);
    updateLocal(rule.source, { field_mapping: JSON.stringify({ fields }) });
  };

  const save = async (rule: RoutingRule) => {
    await api.put('/api/v1/routing', {
      source: rule.source,
      destination: rule.destination,
      enabled: rule.enabled,
      field_mapping: parseMapping(rule),
    });
  };

  const saveAll = async () => {
    try {
      for (const rule of rules) {
        await save(rule);
      }
      setSaved(true);
      setError(null);
    } catch (e: any) {
      setError(e.message);
    }
  };

  return (
    <div className="page">
      <PageHeader
        title="Настройки маршрутизации"
        subtitle="Настройте, куда направлять заявки из каждого канала"
      >
        <button className="btn-primary" onClick={saveAll}>Сохранить изменения</button>
      </PageHeader>

      {saved && (
        <div className="card p-3.5 border-emerald-200 bg-emerald-50 text-emerald-700 text-sm flex items-center gap-2">
          ✓ Изменения сохранены
        </div>
      )}
      {error && <div className="text-sm text-rose-600">{error}</div>}

      <div className="card p-5">
        <div className="text-sm font-semibold text-slate-900 mb-4">Каналы и назначения</div>
        <div className="space-y-2">
          {rules.map((rule) => (
            <div
              key={rule.id}
              className="flex flex-col sm:flex-row sm:items-center gap-3 sm:gap-4 py-3 px-2 rounded-xl hover:bg-slate-50 transition"
            >
              <div className="flex items-center gap-3 sm:w-56">
                <SourceBadge source={rule.source} />
                <span className="text-xs text-slate-400">{sourceLabel(rule.source)}</span>
              </div>
              <span className="hidden sm:block text-slate-300">→</span>
              <div className="flex items-center gap-3 flex-1">
                <select
                  className="select w-full sm:w-44"
                  value={rule.destination}
                  onChange={(e) => updateLocal(rule.source, { destination: e.target.value as RoutingRule['destination'] })}
                >
                  {DESTINATIONS.map((d) => <option key={d.key} value={d.key}>{d.label}</option>)}
                </select>
                <label className="flex items-center gap-2 text-xs text-slate-500 cursor-pointer select-none">
                  <Toggle checked={rule.enabled} onChange={(v) => updateLocal(rule.source, { enabled: v })} />
                  канал подключен
                </label>
              </div>
            </div>
          ))}
        </div>
      </div>

      <div className="card p-5">
        <div className="text-sm font-semibold text-slate-900 mb-1">Соответствие полей</div>
        <div className="text-xs text-slate-400 mb-4">
          Все каналы используют единый формат данных для передачи в интеграционный слой.
          Отметьте обязательные поля — без них доставка в назначение отклоняется.
        </div>
        {rules.map((rule) => (
          <div key={rule.id} className="mb-7 last:mb-0">
            <div className="flex items-center gap-2 mb-2">
              <SourceBadge source={rule.source} />
              <span className="text-xs text-slate-400">маппинг полей</span>
            </div>
            <div className="overflow-x-auto rounded-xl border border-slate-100">
              <table className="w-full text-sm min-w-[420px]">
                <thead className="bg-slate-50/80 text-slate-500 text-xs">
                  <tr>
                    <th className="text-left px-4 py-2.5 font-medium">Поле в канале</th>
                    <th className="text-left px-4 py-2.5 font-medium">Поле в системе</th>
                    <th className="text-left px-4 py-2.5 font-medium">Обязательное</th>
                  </tr>
                </thead>
                <tbody>
                  {parseMapping(rule).map((f) => (
                    <tr key={f.from} className="border-t border-slate-100">
                      <td className="px-4 py-2.5">{fieldLabel(f.from)}</td>
                      <td className="px-4 py-2.5 font-mono text-xs text-slate-500">{f.to}</td>
                      <td className="px-4 py-2.5">
                        <Toggle checked={f.required} onChange={() => toggleRequired(rule, f.from)} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        ))}
        <div className="bg-accent-soft text-blue-800 text-xs rounded-xl p-3.5 mt-2">
          💡 «База данных» — источник истины (заявки уже хранятся в журнале). «Excel»
          выгружает файл на сервере, «CRM» — заготовка для будущего API.
        </div>
      </div>
    </div>
  );
}

function Toggle({ checked, onChange }: { checked: boolean; onChange: (v: boolean) => void }) {
  return (
    <button
      type="button"
      className={`w-10 h-[22px] rounded-full transition-colors relative shrink-0 ${
        checked ? 'bg-accent' : 'bg-slate-200'
      }`}
      onClick={() => onChange(!checked)}
    >
      <span
        className={`absolute top-[3px] w-4 h-4 bg-white rounded-full shadow transition-all ${
          checked ? 'left-[22px]' : 'left-[3px]'
        }`}
      />
    </button>
  );
}

function parseMapping(rule: RoutingRule): RoutingFieldRule[] {
  if (!rule.field_mapping) return [];
  try {
    return JSON.parse(rule.field_mapping).fields ?? [];
  } catch {
    return [];
  }
}

function fieldLabel(from: string) {
  switch (from) {
    case 'client_name':
      return 'ФИО заявителя';
    case 'phone':
      return 'Номер телефона';
    case 'address':
      return 'Адрес';
    case 'apartment':
      return 'Квартира';
    case 'description':
      return 'Описание проблемы';
    case 'category':
      return 'Категория';
    default:
      return from;
  }
}
