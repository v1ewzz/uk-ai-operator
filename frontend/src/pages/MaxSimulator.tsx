import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api';
import PageHeader from '../components/PageHeader';

interface ChatMessage {
  direction: 'in' | 'out';
  text: string;
  at: string;
}

/**
 * Dev-инструмент: чат-симулятор MAX без токена бота.
 * Полный сценарий ТЗ §8.A: житель пишет → бот уточняет → заявка создаётся.
 */
export default function MaxSimulator() {
  const [chatId, setChatId] = useState('100001');
  const [name, setName] = useState('Иван');
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [text, setText] = useState('');
  const [sending, setSending] = useState(false);
  const bottomRef = useRef<HTMLDivElement>(null);

  const refresh = useCallback(async (id: string) => {
    try {
      const data = await api.get<{ messages: ChatMessage[] }>(
        `/api/v1/dev/max/messages?chatId=${encodeURIComponent(id)}`);
      setMessages(data.messages);
    } catch {
      // канал MAX может работать в режиме api — симулятор недоступен
    }
  }, []);

  useEffect(() => {
    refresh(chatId);
  }, [chatId, refresh]);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages]);

  const send = async () => {
    if (!text.trim()) return;
    setSending(true);
    try {
      const data = await api.post<{ messages: ChatMessage[] }>('/api/v1/dev/max/simulate', {
        chatId,
        text: text.trim(),
        name,
      });
      setMessages(data.messages);
      setText('');
    } catch (e: any) {
      setMessages((prev) => [...prev,
        { direction: 'out', text: `[ошибка] ${e.message}`, at: new Date().toISOString() }]);
    } finally {
      setSending(false);
    }
  };

  const reset = async () => {
    await api.post('/api/v1/dev/max/reset', { chatId });
    setMessages([]);
  };

  return (
    <div className="page max-w-2xl">
      <PageHeader
        title="Симулятор MAX"
        subtitle="Вспомогательный экран: имитирует сообщения жителя без токена бота. В режиме MAX_MODE=api бот работает через Bot API"
      />

      <div className="card p-3 grid grid-cols-1 sm:grid-cols-[1fr_1fr_auto] gap-2 items-end">
        <div>
          <label className="text-[11px] font-medium text-slate-400">ID чата</label>
          <input className="input mt-1" value={chatId} onChange={(e) => setChatId(e.target.value)} />
        </div>
        <div>
          <label className="text-[11px] font-medium text-slate-400">Имя жителя</label>
          <input className="input mt-1" value={name} onChange={(e) => setName(e.target.value)} />
        </div>
        <button className="btn-ghost h-[42px]" onClick={reset}>Сбросить</button>
      </div>

      <div className="card p-4 h-96 overflow-y-auto flex flex-col gap-2 bg-[#F8FAFF]">
        {messages.length === 0 && (
          <div className="text-slate-300 text-sm text-center py-10 leading-relaxed">
            Напишите как житель:<br />
            <span className="text-slate-500">«Протекает труба под раковиной»</span>
          </div>
        )}
        {messages.map((m, i) => (
          <div key={i} className={`flex ${m.direction === 'in' ? 'justify-start' : 'justify-end'}`}>
            <div
              className={`max-w-[85%] px-3.5 py-2 rounded-2xl text-sm whitespace-pre-line ${
                m.direction === 'in'
                  ? 'bg-white border border-slate-200 text-slate-700 rounded-bl-md shadow-card'
                  : 'bg-gradient-to-br from-accent to-indigo-500 text-white rounded-br-md shadow-glow'
              }`}
            >
              {m.text}
            </div>
          </div>
        ))}
        <div ref={bottomRef} />
      </div>

      <div className="card p-3 flex gap-2">
        <input
          className="input flex-1"
          placeholder="Сообщение от жителя…"
          value={text}
          onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => e.key === 'Enter' && send()}
        />
        <button className="btn-primary" onClick={send} disabled={sending}>
          {sending ? '…' : 'Отправить'}
        </button>
      </div>
    </div>
  );
}
