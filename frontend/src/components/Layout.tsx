import { NavLink, useNavigate } from 'react-router-dom';
import { ReactNode, useState } from 'react';
import { logout } from '../api';

const NAV = [
  { to: '/', label: 'Главная', icon: '🏠' },
  { to: '/requests', label: 'Заявки', icon: '📋' },
  { to: '/routing', label: 'Маршрутизация', icon: '🔀' },
  { to: '/deliveries', label: 'Доставка', icon: '📦' },
  { to: '/dev/max', label: 'Симулятор MAX', icon: '💬' },
  { to: '/call', label: 'Тестовый звонок', icon: '📞' },
];

function Logo() {
  return (
    <div className="flex items-center gap-3">
      <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-accent to-indigo-500 flex items-center justify-center shadow-glow">
        <svg viewBox="0 0 24 24" className="w-6 h-6" fill="none">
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
      <div className="leading-tight">
        <div className="text-white font-semibold text-[15px]">
          Интеграционная платформа
        </div>
        <div className="text-[11px] text-slate-400">ИИ-оператор для УК</div>
      </div>
    </div>
  );
}

function NavList({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
      <div className="px-3 pt-1 pb-2 text-[11px] uppercase tracking-wider text-slate-500">
        Платформа
      </div>
      {NAV.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          onClick={onNavigate}
          className={({ isActive }) =>
            `flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm transition-all duration-150 ${
              isActive
                ? 'bg-gradient-to-r from-accent to-indigo-500 text-white shadow-glow font-medium'
                : 'text-slate-300 hover:bg-white/5 hover:text-white'
            }`
          }
        >
          <span className="text-base">{item.icon}</span>
          {item.label}
        </NavLink>
      ))}
    </nav>
  );
}

export default function Layout({ children }: { children: ReactNode }) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const navigate = useNavigate();

  const onLogout = async () => {
    await logout();
    window.location.href = '/login';
  };

  return (
    <div className="min-h-screen">
      {/* Шапка для мобильных */}
      <header className="md:hidden sticky top-0 z-30 bg-navy-900 text-white flex items-center gap-3 px-4 h-14">
        <button
          aria-label="Меню"
          className="p-2 -m-2 rounded-lg hover:bg-white/10"
          onClick={() => setMobileOpen(true)}
        >
          <svg viewBox="0 0 24 24" className="w-6 h-6" fill="none" stroke="currentColor" strokeWidth="2">
            <path d="M4 7h16M4 12h16M4 17h16" strokeLinecap="round" />
          </svg>
        </button>
        <div className="font-semibold text-[15px]">Интеграционная платформа</div>
      </header>

      {/* Затемнение при открытом меню на мобильных */}
      {mobileOpen && (
        <div
          className="md:hidden fixed inset-0 z-40 bg-navy-950/60 backdrop-blur-sm"
          onClick={() => setMobileOpen(false)}
        />
      )}

      {/* Боковая панель */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 w-64 bg-gradient-to-b from-navy-900 to-navy-950 flex flex-col
          transition-transform duration-200 md:translate-x-0 ${
            mobileOpen ? 'translate-x-0' : '-translate-x-full'
          }`}
      >
        <div className="px-5 py-5 border-b border-white/10">
          <Logo />
        </div>
        <NavList onNavigate={() => setMobileOpen(false)} />
        <div className="p-4 border-t border-white/10">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-full bg-gradient-to-br from-indigo-400 to-accent flex items-center justify-center text-white text-sm font-semibold">
              А
            </div>
            <div className="min-w-0 flex-1">
              <div className="text-sm text-white truncate">Администратор</div>
              <button
                onClick={onLogout}
                className="text-xs text-slate-400 hover:text-white transition"
              >
                Выйти
              </button>
            </div>
          </div>
        </div>
      </aside>

      {/* Контент */}
      <main className="md:ml-64 p-4 sm:p-6 lg:p-8">{children}</main>
    </div>
  );
}
