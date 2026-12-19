import React, { useRef, useState } from 'react';
import { Upload, FileText, CheckCircle2, AlertCircle, Trash2, Sparkles, X } from 'lucide-react';

export default function DocumentSidebar({
  documents,
  totalChunks,
  uploading,
  uploadStatus,
  onUploadFile,
  onLoadSamples,
  onDeleteDocument,
  onClearChat,
}) {
  const [dragging, setDragging] = useState(false);
  const fileInputRef = useRef(null);

  const handleDrop = (e) => {
    e.preventDefault();
    setDragging(false);
    const file = e.dataTransfer.files?.[0];
    if (file) {
      onUploadFile(file);
    }
  };

  return (
    <aside className="sidebar">
      <div className="brand-row">
        <div className="brand-icon">⚡</div>
        <div>
          <div className="brand-title">Axlero RAG</div>
          <div className="brand-sub">Enterprise Document Assistant</div>
        </div>
      </div>

      <div
        className={`dropzone ${dragging ? 'dragging' : ''}`}
        onClick={() => !uploading && fileInputRef.current?.click()}
        onDragOver={(e) => {
          e.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={handleDrop}
      >
        <Upload size={22} style={{ margin: '0 auto 0.45rem', color: '#38bdf8' }} />
        <div style={{ fontWeight: 600, fontSize: '0.86rem' }}>
          {uploading ? 'Extracting & Embedding...' : 'Upload PDF / Text Document'}
        </div>
        <div style={{ fontSize: '0.73rem', color: '#94a3b8', marginTop: '0.2rem' }}>
          Click or drop PDF, TXT, MD, or CSV
        </div>
        <input
          ref={fileInputRef}
          type="file"
          accept=".pdf,.txt,.md,.csv"
          style={{ display: 'none' }}
          disabled={uploading}
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) onUploadFile(file);
            e.target.value = '';
          }}
        />
      </div>

      <button className="sample-btn" onClick={onLoadSamples} disabled={uploading}>
        <Sparkles size={15} />
        Load Axlero Sample Policies
      </button>

      {uploadStatus && (
        <div className={`status-banner ${uploadStatus.type}`}>
          {uploadStatus.type === 'success' ? (
            <CheckCircle2 size={16} style={{ flexShrink: 0, marginTop: 1 }} />
          ) : (
            <AlertCircle size={16} style={{ flexShrink: 0, marginTop: 1 }} />
          )}
          <span>{uploadStatus.text}</span>
        </div>
      )}

      <div className="section-label">
        <span>Knowledge Base ({documents.length})</span>
        <span>{totalChunks} chunks</span>
      </div>

      <div className="doc-list">
        {documents.length === 0 ? (
          <div style={{ fontSize: '0.78rem', color: '#64748b', textAlign: 'center', marginTop: '1rem' }}>
            No documents embedded yet. Upload a file or click "Load Axlero Sample Policies".
          </div>
        ) : (
          documents.map((doc) => (
            <div key={doc.fileName} className="doc-card">
              <div className="doc-name" title={doc.fileName}>
                <FileText size={15} color="#38bdf8" style={{ flexShrink: 0 }} />
                <span>{doc.fileName}</span>
              </div>
              <div className="doc-meta">
                {typeof doc.chunksCreated === 'number' && (
                  <span className="chunk-pill">{doc.chunksCreated}c</span>
                )}
                <button
                  className="icon-btn"
                  title={`Remove ${doc.fileName}`}
                  onClick={() => onDeleteDocument(doc.fileName)}
                >
                  <X size={14} />
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      <button className="clear-btn" onClick={onClearChat}>
        <Trash2 size={15} />
        Clear Conversation
      </button>
    </aside>
  );
}
