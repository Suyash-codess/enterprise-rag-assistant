import React, { useState } from 'react';
import { Bot, User, Code2, ShieldCheck } from 'lucide-react';

export default function ChatMessage({ message }) {
  const [showJson, setShowJson] = useState(false);

  return (
    <div className={`msg-row ${message.role}`}>
      <div className={`avatar ${message.role}`}>
        {message.role === 'ai' ? <Bot size={18} /> : <User size={18} />}
      </div>

      <div className="bubble">
        <div>{message.text || '...'}</div>

        {message.role === 'ai' && (message.integrity || typeof message.confidence === 'number') && (
          <div className="integrity-row">
            {message.integrity && (
              <span className={`integrity-pill ${message.integrity.status === 'VALID' ? '' : 'warn'}`}>
                <ShieldCheck size={11} style={{ display: 'inline', marginRight: 4, verticalAlign: '-1px' }} />
                Citations: {message.integrity.status}
              </span>
            )}
            {typeof message.confidence === 'number' && message.confidence > 0 && (
              <span className="mode-badge">
                Confidence: {(message.confidence * 100).toFixed(0)}%
              </span>
            )}
          </div>
        )}

        {message.citations && message.citations.length > 0 && (
          <div className="citations-section">
            <div className="citations-title">
              Verified Sources & Citations ({message.citations.length})
            </div>
            {message.citations.map((c, idx) => (
              <div key={`${c.sourceId || idx}`} className="citation-card">
                <div className="citation-top">
                  <span>
                    {c.sourceId ? `[${c.sourceId}] ` : ''}
                    {c.documentName}
                  </span>
                  <span style={{ color: '#94a3b8', fontSize: '0.72rem' }}>
                    Chunk #{c.chunkIndex}
                  </span>
                </div>
                <div className="citation-excerpt">"{c.excerpt}"</div>
              </div>
            ))}
          </div>
        )}

        {message.rawPayload && (
          <div>
            <button className="json-toggle-btn" onClick={() => setShowJson((v) => !v)}>
              <Code2 size={14} />
              {showJson ? 'Hide Java Record JSON' : 'Inspect Java Record JSON (POJO)'}
            </button>
            {showJson && (
              <pre className="json-pre">{JSON.stringify(message.rawPayload, null, 2)}</pre>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
