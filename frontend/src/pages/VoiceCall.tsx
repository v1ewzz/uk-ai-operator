import { useEffect, useRef, useState } from 'react';
import PageHeader from '../components/PageHeader';

interface Turn {
  speaker: 'resident' | 'bot';
  text: string;
}

type Phase = 'idle' | 'connecting' | 'active';

/**
 * Голосовой канал (ТЗ §8.B): браузерный звонок.
 * Микрофон → WebSocket → STT → диалог → TTS/субтитры.
 * Текст работает всегда: первый отправленный текст сам открывает звонок —
 * это и есть «эмуляция распознанной речи» в песочнице.
 */
export default function VoiceCall() {
  const [phase, setPhase] = useState<Phase>('idle');
  const [turns, setTurns] = useState<Turn[]>([]);
  const [notice, setNotice] = useState<string | null>(null);
  const [createdNumber, setCreatedNumber] = useState<number | null>(null);
  const [text, setText] = useState('');
  const [recording, setRecording] = useState(false);
  const [phone, setPhone] = useState('');
  const [sttMock, setSttMock] = useState(true);
  const [duration, setDuration] = useState(0);

  const wsRef = useRef<WebSocket | null>(null);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const audioQueueRef = useRef<string[]>([]);
  const playingRef = useRef(false);
  const pendingTextRef = useRef<string | null>(null);
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [turns]);

  // таймер длительности разговора
  useEffect(() => {
    if (phase !== 'active') return;
    const t = setInterval(() => setDuration((d) => d + 1), 1000);
    return () => clearInterval(t);
  }, [phase]);

  const playAudio = (base64: string) => {
    audioQueueRef.current.push(base64);
    if (playingRef.current) return;
    const playNext = () => {
      const item = audioQueueRef.current.shift();
      if (!item) {
        playingRef.current = false;
        return;
      }
      playingRef.current = true;
      const audio = new Audio(`data:audio/wav;base64,${item}`);
      audio.onended = playNext;
      audio.onerror = playNext;
      audio.play().catch(playNext);
    };
    playNext();
  };

  const connect = (): Promise<WebSocket> =>
    new Promise((resolve, reject) => {
      const proto = window.location.protocol === 'https:' ? 'wss' : 'ws';
      const ws = new WebSocket(`${proto}://${window.location.host}/ws/voice`);
      ws.onopen = () => resolve(ws);
      ws.onerror = () => reject(new Error('Не удалось подключиться к голосовому каналу'));
      ws.onmessage = (event) => {
        const msg = JSON.parse(event.data);
        switch (msg.type) {
          case 'call_started':
            setPhase('active');
            setCreatedNumber(null);
            setDuration(0);
            setSttMock(String(msg.mode ?? '').includes('Mock'));
            // если текст отправили до установления соединения — отправляем сейчас
            if (pendingTextRef.current) {
              const t = pendingTextRef.current;
              pendingTextRef.current = null;
              setTurns((prev) => [...prev, { speaker: 'resident', text: t }]);
              ws.send(JSON.stringify({ type: 'text', text: t }));
            }
            break;
          case 'bot':
            setTurns((prev) => [...prev, { speaker: 'bot', text: msg.text }]);
            break;
          case 'notice':
            setNotice(msg.text);
            break;
          case 'request_created':
            setCreatedNumber(msg.number);
            break;
          case 'audio':
            playAudio(msg.data);
            break;
          case 'call_ended':
            setPhase('idle');
            break;
        }
      };
      ws.onclose = () => setPhase((p) => (p === 'active' ? 'idle' : p));
      wsRef.current = ws;
    });

  /** Отправка текста: если звонка нет — сначала открываем его. */
  const sendText = () => {
    const value = text.trim();
    if (!value) return;
    setText('');
    setNotice(null);
    if (phase === 'idle') {
      setPhase('connecting');
      pendingTextRef.current = value;
      connect()
        .then((ws) => ws.send(JSON.stringify({ type: 'start', phone: phone || undefined })))
        .catch((e) => {
          setPhase('idle');
          pendingTextRef.current = null;
          setNotice(e.message);
        });
      return;
    }
    const ws = wsRef.current;
    if (!ws || ws.readyState !== 1) {
      setNotice('Соединение ещё не установлено, повторите через секунду');
      return;
    }
    setTurns((prev) => [...prev, { speaker: 'resident', text: value }]);
    ws.send(JSON.stringify({ type: 'text', text: value }));
  };

  const startCall = async () => {
    setTurns([]);
    setNotice(null);
    setCreatedNumber(null);
    setPhase('connecting');
    try {
      const ws = await connect();
      ws.send(JSON.stringify({ type: 'start', phone: phone || undefined }));
    } catch (e: any) {
      setPhase('idle');
      setNotice(e.message);
    }
  };

  const toggleRecording = async () => {
    if (recording) {
      recorderRef.current?.stop();
      setRecording(false);
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const recorder = new MediaRecorder(stream);
      chunksRef.current = [];
      recorder.ondataavailable = (e) => {
        if (e.data.size > 0) chunksRef.current.push(e.data);
      };
      recorder.onstop = async () => {
        stream.getTracks().forEach((t) => t.stop());
        const ws = wsRef.current;
        if (!ws) return;
        for (const chunk of chunksRef.current) {
          ws.send(await chunk.arrayBuffer());
        }
        ws.send(JSON.stringify({ type: 'audio_end' }));
      };
      recorder.start();
      recorderRef.current = recorder;
      setRecording(true);
    } catch {
      setNotice('Микрофон недоступен. Введите текст — в песочнице это и есть эмуляция речи.');
    }
  };

  const endCall = () => {
    if (recording) {
      recorderRef.current?.stop();
      setRecording(false);
    }
    wsRef.current?.send(JSON.stringify({ type: 'end' }));
    wsRef.current?.close();
    setPhase('idle');
  };

  const fmtDuration = (d: number) =>
    `${String(Math.floor(d / 60)).padStart(2, '0')}:${String(d % 60).padStart(2, '0')}`;

  return (
    <div className="page max-w-2xl">
      <PageHeader
        title="Тестовый звонок"
        subtitle="Голосовой канал: житель звонит, ИИ ведёт разговор и создаёт заявку"
      />

      {createdNumber && (
        <div className="card p-4 border-emerald-200 bg-emerald-50 text-emerald-800 text-sm flex items-center gap-2">
          ✅ Заявка #{String(createdNumber).padStart(6, '0')} создана и передана в журнал
        </div>
      )}

      <div className="card p-5">
        {phase === 'idle' && (
          <div className="space-y-3">
            <div className="text-sm text-slate-500">Телефон для связи (необязательно):</div>
            <div className="flex gap-2">
              <input
                className="input flex-1"
                placeholder="+7 900 000-00-00"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
              />
              <button className="btn-primary whitespace-nowrap" onClick={startCall}>
                📞 Позвонить
              </button>
            </div>
            <div className="text-xs text-slate-400">
              Можно и не нажимать «Позвонить»: первый отправленный текст сам откроет звонок.
            </div>
          </div>
        )}
        {phase === 'connecting' && (
          <div className="flex items-center gap-3 py-1">
            <span className="w-3 h-3 rounded-full bg-amber-400 animate-pulse" />
            <span className="text-sm text-slate-500">Соединение…</span>
          </div>
        )}
        {phase === 'active' && (
          <div className="flex items-center gap-3">
            <span className="relative flex w-3 h-3">
              <span className="animate-ping absolute inline-flex w-full h-full rounded-full bg-emerald-400 opacity-60" />
              <span className="relative inline-flex w-3 h-3 rounded-full bg-emerald-500" />
            </span>
            <span className="text-sm text-slate-600">
              Разговор идёт · <span className="font-mono">{fmtDuration(duration)}</span>
              {sttMock && <span className="text-slate-400"> · речь: песочница</span>}
            </span>
            <button className="btn-danger ml-auto" onClick={endCall}>
              Завершить
            </button>
          </div>
        )}
      </div>

      <div className="card p-4 h-[22rem] sm:h-96 overflow-y-auto flex flex-col gap-2">
        {turns.length === 0 && phase === 'idle' && (
          <div className="text-slate-300 text-sm text-center py-10 leading-relaxed">
            Напишите как житель — например:<br />
            <span className="text-slate-500">«Отопление не работает, батарея холодная»</span>
          </div>
        )}
        {turns.map((t, i) => (
          <div key={i} className={`flex ${t.speaker === 'resident' ? 'justify-start' : 'justify-end'}`}>
            <div
              className={`max-w-[85%] px-3.5 py-2 rounded-2xl text-sm whitespace-pre-line ${
                t.speaker === 'resident'
                  ? 'bg-slate-100 text-slate-700 rounded-bl-md'
                  : 'bg-gradient-to-br from-accent to-indigo-500 text-white rounded-br-md shadow-glow'
              }`}
            >
              {t.text}
            </div>
          </div>
        ))}
        {phase === 'connecting' && (
          <div className="text-slate-300 text-xs text-center mt-2">оператор подключается…</div>
        )}
        <div ref={bottomRef} />
      </div>

      {notice && (
        <div className="text-xs text-amber-700 bg-amber-50 border border-amber-200 rounded-xl px-3 py-2">
          {notice}
        </div>
      )}

      <div className="card p-3 space-y-2">
        <div className="flex gap-2">
          <input
            className="input flex-1"
            placeholder="Эмуляция распознанной речи: введите текст…"
            value={text}
            onChange={(e) => setText(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && sendText()}
          />
          <button className="btn-primary" onClick={sendText}>
            Отправить
          </button>
        </div>
        <button
          className={`btn w-full ${recording ? 'bg-rose-100 text-rose-700' : 'bg-slate-100 text-slate-600'}`}
          onClick={toggleRecording}
          disabled={phase !== 'active' || sttMock}
          title={sttMock ? 'Нужен ключ SaluteSpeech: SPEECH_PROVIDER=salutespeech в .env' : undefined}
        >
          {sttMock
            ? '🎤 Микрофон — недоступен в песочнице (нужен ключ SaluteSpeech)'
            : recording
              ? '⏺ Идёт запись… нажмите, чтобы отправить речь на распознавание'
              : '🎤 Говорить'}
        </button>
      </div>

      <div className="card p-4 text-xs text-slate-500 space-y-1.5 leading-relaxed">
        <div className="font-semibold text-slate-700 text-sm">Как проверить разговор и распознавание</div>
        <div>
          1. Введите текст («протекает труба») — бот задаст уточняющие вопросы, как настоящий
          оператор. Это эмуляция того, что речь уже распознана.
        </div>
        <div>
          2. Заявка создастся с source=phone и расшифровкой диалога — появится в «Журнале заявок».
        </div>
        <div>
          3. Настоящее распознавание речи включается ключом SaluteSpeech:
          <span className="font-mono text-[11px]"> SPEECH_PROVIDER=salutespeech</span> +
          <span className="font-mono text-[11px]"> SALUTE_API_KEY</span> в .env — после этого
          заработает и микрофон.
        </div>
      </div>
    </div>
  );
}
