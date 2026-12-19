import React, { useEffect, useRef, useState } from 'react';
import { Send, Bot } from 'lucide-react';
import DocumentSidebar from './components/DocumentSidebar.jsx';
import ChatMessage from './components/ChatMessage.jsx';

const SAMPLE_QUESTIONS = [
  'What are the core collaboration hours at Axlero?',
  'How many excused medical leave days do interns get?',
  'How does the RAG assistant prevent hallucinations?',
  'What is the home office stipend policy?',
];

export default function App() {
  const [messages, setMessages] = useState([
    {
      id: 'welcome',
      role: 'ai',
      text: 'Hello! I am the Axlero Enterprise RAG Document Assistant. Upload corporate PDFs or click "Load Axlero Sample Policies" on the left, then ask questions in SSE Streaming or Structured POJO mode.',
      citations: [],
    },
  ]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const [mode, setMode] = useState('stream'); // 'stream' | 'structured'
  const [health, setHealth] = useState({ online: false, aiMode: 'offline', vectorStore: 'simple' });
  const [documents, setDocuments] = useState([]);
  const [totalChunks, setTotalChunks] = useState(0);
  const [uploading, setUploading] = useState(false);
  const [uploadStatus, setUploadStatus] = useState(null);
  const chatBottomRef = useRef(null);

  useEffect(() => {
    refreshHealth();
    refreshStats();
  }, []);

  useEffect(() => {
    chatBottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, loading]);

  const refreshHealth = async () => {
    try {
      const res = await fetch('/api/health');
      if (res.ok) {
        const data = await res.json();
        setHealth({
          online: true,
          aiMode: data.aiMode || 'live',
          chatModel: data.chatModel || 'llm',
          vectorStore: data.vectorStore || 'simple',
        });
      } else {
        setHealth({ online: false, aiMode: 'offline', vectorStore: 'simple' });
      }
    } catch {
      setHealth({ online: false, aiMode: 'offline', vectorStore: 'simple' });
    }
  };

  const refreshStats = async () => {
    try {
      const res = await fetch('/api/documents/stats');
      if (res.ok) {
        const data = await res.json();
        setDocuments(data.documentDetails || []);
        setTotalChunks(data.totalChunks || 0);
      }
    } catch {
      // Backend offline
    }
  };

  const handleUploadFile = async (file) => {
    setUploading(true);
    setUploadStatus(null);
    const formData = new FormData();
    formData.append('file', file);

    try {
      const res = await fetch('/api/documents/upload', { method: 'POST', body: formData });
      const data = await res.json();
      if (res.ok) {
        setUploadStatus({
          type: 'success',
          text: `Embedded "${data.fileName}" (${data.chunksCreated} chunks)`,
        });
        await refreshStats();
        await refreshHealth();
      } else {
        setUploadStatus({ type: 'error', text: data.error || 'Document upload failed.' });
      }
    } catch {
      setUploadStatus({
        type: 'error',
        text: 'Cannot reach backend on port 8080. Start Spring Boot first.',
      });
    } finally {
      setUploading(false);
    }
  };

  const handleLoadSamples = async () => {
    setUploading(true);
    setUploadStatus(null);
    try {
      const res = await fetch('/api/documents/samples', { method: 'POST' });
      const data = await res.json();
      if (res.ok) {
        setUploadStatus({
          type: 'success',
          text: `Loaded ${data.loadedCount} sample Axlero policy documents.`,
        });
        await refreshStats();
        await refreshHealth();
      } else {
        setUploadStatus({ type: 'error', text: data.error || 'Failed to load samples.' });
      }
    } catch {
      setUploadStatus({
        type: 'error',
        text: 'Cannot reach backend on port 8080. Start Spring Boot first.',
      });
    } finally {
      setUploading(false);
    }
  };

  const handleDeleteDocument = async (fileName) => {
    try {
      const res = await fetch(`/api/documents/${encodeURIComponent(fileName)}`, {
        method: 'DELETE',
      });
      if (res.ok) {
        setUploadStatus({ type: 'success', text: `Removed "${fileName}" from Vector Store.` });
        await refreshStats();
      }
    } catch {
      setUploadStatus({ type: 'error', text: 'Failed to delete document.' });
    }
  };

  const streamRagAnswer = async (questionText) => {
    const aiId = `${Date.now()}-ai`;
    setMessages((prev) => [
      ...prev,
      { id: aiId, role: 'ai', text: '', citations: [] },
    ]);

    const res = await fetch('/api/chat/stream', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
      body: JSON.stringify({ question: questionText }),
    });

    if (!res.ok || !res.body) {
      throw new Error('Streaming request failed.');
    }

    const reader = res.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';

    const handleBlock = (block) => {
      let eventName = 'message';
      const dataLines = [];
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) eventName = line.slice(6).trim();
        else if (line.startsWith('data:')) dataLines.push(line.slice(5).trimStart());
      }
      const raw = dataLines.join('\n');
      if (!raw || raw === '"[DONE]"' || raw === '[DONE]') return;

      try {
        const parsed = JSON.parse(raw);
        if (eventName === 'citations') {
          setMessages((prev) =>
            prev.map((m) => (m.id === aiId ? { ...m, citations: parsed.citations || [] } : m))
          );
        } else if (eventName === 'token') {
          const piece = parsed.text || '';
          setMessages((prev) =>
            prev.map((m) => (m.id === aiId ? { ...m, text: m.text + piece } : m))
          );
        } else if (eventName === 'integrity') {
          setMessages((prev) =>
            prev.map((m) => (m.id === aiId ? { ...m, integrity: parsed } : m))
          );
        } else if (eventName === 'error') {
          setMessages((prev) =>
            prev.map((m) => (m.id === aiId ? { ...m, text: parsed.error || 'Streaming error.' } : m))
          );
        }
      } catch {
        // Ignore partial chunk
      }
    };

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const parts = buffer.split('\n\n');
      buffer = parts.pop() || '';
      parts.forEach(handleBlock);
    }
    if (buffer.trim()) handleBlock(buffer);
  };

  const fetchStructuredAnswer = async (questionText) => {
    const res = await fetch('/api/chat/structured', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ question: questionText }),
    });
    if (!res.ok) {
      throw new Error('Structured RAG endpoint failed.');
    }
    const data = await res.json();
    setMessages((prev) => [
      ...prev,
      {
        id: `${Date.now()}-ai`,
        role: 'ai',
        text: data.answer,
        citations: data.citations || [],
        integrity: data.citationIntegrity,
        confidence: data.confidenceScore,
        rawPayload: data,
      },
    ]);
  };

  const sendQuestion = async (overrideText) => {
    const questionText = (overrideText ?? input).trim();
    if (!questionText || loading) return;

    if (!overrideText) setInput('');
    setMessages((prev) => [
      ...prev,
      { id: `${Date.now()}-user`, role: 'user', text: questionText },
    ]);
    setLoading(true);

    try {
      if (mode === 'stream') {
        await streamRagAnswer(questionText);
      } else {
        await fetchStructuredAnswer(questionText);
      }
      await refreshHealth();
    } catch {
      setMessages((prev) => [
        ...prev,
        {
          id: `${Date.now()}-err`,
          role: 'ai',
          text: 'Unable to reach Spring Boot backend at http://localhost:8080. Please check that the server is running.',
          citations: [],
        },
      ]);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="app-layout">
      <DocumentSidebar
        documents={documents}
        totalChunks={totalChunks}
        uploading={uploading}
        uploadStatus={uploadStatus}
        onUploadFile={handleUploadFile}
        onLoadSamples={handleLoadSamples}
        onDeleteDocument={handleDeleteDocument}
        onClearChat={() =>
          setMessages([
            {
              id: 'cleared',
              role: 'ai',
              text: 'Conversation cleared. Ask another question about your uploaded documents.',
              citations: [],
            },
          ])
        }
      />

      <main className="chat-workspace">
        <header className="topbar">
          <div className="health-pill">
            <span className={`dot ${health.online ? 'online' : 'offline'}`} />
            <span>{health.online ? 'Spring AI RAG Engine Active' : 'Backend Offline'}</span>
            {health.online && (
              <span className="mode-badge">
                {health.aiMode === 'demo' ? 'Demo Mode (Local)' : `Live: ${health.chatModel}`} • {health.vectorStore}
              </span>
            )}
          </div>

          <div className="mode-toggle" title="Switch between SSE Streaming and Structured POJO output">
            <button
              className={`mode-btn ${mode === 'stream' ? 'active' : ''}`}
              onClick={() => setMode('stream')}
            >
              SSE Stream
            </button>
            <button
              className={`mode-btn ${mode === 'structured' ? 'active' : ''}`}
              onClick={() => setMode('structured')}
            >
              Structured POJO
            </button>
          </div>
        </header>

        <div className="messages-scroll">
          {messages.map((msg) => (
            <ChatMessage key={msg.id} message={msg} />
          ))}

          {loading && mode === 'structured' && (
            <div className="msg-row ai">
              <div className="avatar ai">
                <Bot size={18} />
              </div>
              <div className="bubble" style={{ color: '#94a3b8', fontStyle: 'italic' }}>
                Searching vector embeddings & mapping Structured POJO...
              </div>
            </div>
          )}
          <div ref={chatBottomRef} />
        </div>

        <div className="composer-wrap">
          <div className="prompt-chips">
            {SAMPLE_QUESTIONS.map((q) => (
              <button
                key={q}
                className="prompt-chip"
                onClick={() => sendQuestion(q)}
                disabled={loading}
              >
                {q}
              </button>
            ))}
          </div>

          <div className="composer-box">
            <textarea
              placeholder="Ask a question grounded in your uploaded documents (Enter to send)..."
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  sendQuestion();
                }
              }}
            />
            <button
              className="send-btn"
              onClick={() => sendQuestion()}
              disabled={!input.trim() || loading}
            >
              <Send size={17} />
            </button>
          </div>
        </div>
      </main>
    </div>
  );
}
