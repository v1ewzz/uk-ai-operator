import { useEffect, useState } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { api } from './api';
import Layout from './components/Layout';
import Login from './pages/Login';
import Dashboard from './pages/Dashboard';
import Requests from './pages/Requests';
import Routing from './pages/Routing';
import Deliveries from './pages/Deliveries';
import MaxSimulator from './pages/MaxSimulator';
import VoiceCall from './pages/VoiceCall';

/** Проверка сессии лёгким авторизованным запросом. */
function useAuth() {
  const [authenticated, setAuthenticated] = useState<boolean | null>(null);
  const location = useLocation();

  useEffect(() => {
    if (authenticated === false && location.pathname === '/login') return;
    api
      .get('/api/v1/routing')
      .then(() => setAuthenticated(true))
      .catch((e) => setAuthenticated(e.status === 401 ? false : authenticated));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.pathname]);

  return { authenticated, setAuthenticated };
}

export default function App() {
  const { authenticated, setAuthenticated } = useAuth();

  if (authenticated === null) {
    return (
      <div className="min-h-screen flex items-center justify-center text-slate-400 text-sm">
        Загрузка…
      </div>
    );
  }

  if (!authenticated) {
    return <Login onSuccess={() => setAuthenticated(true)} />;
  }

  return (
    <Layout>
      <Routes>
        <Route path="/" element={<Dashboard />} />
        <Route path="/requests" element={<Requests />} />
        <Route path="/routing" element={<Routing />} />
        <Route path="/deliveries" element={<Deliveries />} />
        <Route path="/dev/max" element={<MaxSimulator />} />
        <Route path="/call" element={<VoiceCall />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Layout>
  );
}
