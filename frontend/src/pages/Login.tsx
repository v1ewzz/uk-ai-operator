import { FormEvent, useState } from 'react';
import { login } from '../api';

export default function Login({ onSuccess }: { onSuccess: () => void }) {
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(username, password);
      onSuccess();
    } catch (err: any) {
      setError(err.message ?? 'Ошибка входа');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-navy-950 via-navy-900 to-indigo-950 p-4 relative overflow-hidden">
      {/* декоративные пятна света */}
      <div className="absolute -top-24 -left-24 w-96 h-96 rounded-full bg-accent/20 blur-3xl" />
      <div className="absolute -bottom-32 -right-16 w-[28rem] h-[28rem] rounded-full bg-indigo-500/15 blur-3xl" />

      <form
        onSubmit={onSubmit}
        className="relative w-full max-w-sm bg-white/95 backdrop-blur rounded-2xl shadow-pop p-8 space-y-4"
      >
        <div className="flex flex-col items-center text-center gap-3">
          <div className="w-14 h-14 rounded-2xl bg-gradient-to-br from-accent to-indigo-500 shadow-glow flex items-center justify-center">
            <svg viewBox="0 0 24 24" className="w-8 h-8" fill="none">
              <path
                d="M4 7a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3h-6l-5 4v-4a3 3 0 0 1-2-3V7z"
                fill="white"
                fillOpacity=".95"
              />
              <circle cx="9" cy="10.5" r="1.1" fill="#2563EB" />
              <circle cx="12" cy="10.5" r="1.1" fill="#2563EB" />
              <circle cx="15" cy="10.5" r="1.1" fill="#2563EB" />
            </svg>
          </div>
          <div>
            <div className="text-lg font-bold tracking-tight text-slate-900">
              Интеграционная платформа
            </div>
            <div className="text-sm text-slate-500 mt-0.5">ИИ-оператор для УК · вход администратора</div>
          </div>
        </div>

        <div>
          <label className="text-xs font-medium text-slate-500">Логин</label>
          <input
            className="input mt-1"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            autoComplete="username"
          />
        </div>
        <div>
          <label className="text-xs font-medium text-slate-500">Пароль</label>
          <input
            className="input mt-1"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete="current-password"
          />
        </div>

        {error && (
          <div className="text-sm text-rose-600 bg-rose-50 rounded-xl px-3 py-2">{error}</div>
        )}

        <button className="btn-primary w-full !py-2.5" disabled={busy}>
          {busy ? 'Входим…' : 'Войти'}
        </button>
        <div className="text-[11px] text-slate-400 text-center leading-relaxed">
          Логин/пароль задаются в .env (ADMIN_USER / ADMIN_PASSWORD),
          по умолчанию admin/admin
        </div>
      </form>
    </div>
  );
}
