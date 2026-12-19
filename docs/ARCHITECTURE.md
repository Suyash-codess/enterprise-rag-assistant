# Architecture & Engineering Design — Enterprise RAG Document Assistant

## 1. End-to-End RAG Flow

```mermaid
flowchart LR
    U[React Chat UI] -->|1. Upload PDF/TXT| DC[DocumentController]
    DC --> DIS[DocumentIngestionService]
    DIS -->|PDFBox / UTF-8| SPL[TokenTextSplitter]
    SPL -->|Chunks + Metadata| VS[(VectorStore: Simple / PgVector)]

    U -->|2. Question| CC[ChatController]
    CC --> RS[RagService]
    RS -->|Similarity Search| VS
    VS -->|Top-K Chunks| RS
    RS -->|PromptTemplate + Format| LLM[ChatClient -> Gemini / Ollama / OpenAI]
    LLM -->|JSON / Stream| BOC[BeanOutputConverter -> Java Record]
    BOC -->|Grounded Answer + Citations| U
```

## 2. Key Design Decisions
1. **Dual VectorStore Strategy**: Defaults to `SimpleVectorStore` (persisted to `vectorstore.json` + `vectorstore-manifest.json`) so local demos run with zero external infrastructure, while activating `--spring.profiles.active=pgvector` switches seamlessly to PostgreSQL + `pgvector`.
2. **Externalized `.st` PromptTemplates**: Prompts live in `src/main/resources/prompts/` rather than hardcoded Java strings, enforcing untrusted-document isolation and strict abstention when context is missing.
3. **Structured Output + Citation Integrity**: `BeanOutputConverter` maps LLM output to strongly typed Java Records (`StructuredRagResponse`), and `CitationIntegrityService` validates inline `[S1]`/`[S2]` references against retrieved document IDs.
4. **Real-Time SSE Streaming**: `/api/chat/stream` emits `citations` first, streams live tokens (`token`), and finishes with `done` over Server-Sent Events (`SseEmitter`).
