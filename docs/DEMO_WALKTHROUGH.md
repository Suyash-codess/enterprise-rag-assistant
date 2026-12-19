# 7 PM Review Presentation & Explanation Guide

Use this cheat-sheet during your Axlero Solutions review to explain every layer of the system clearly.

---

## 1. Opening Context (30 Seconds)
> *"Our enterprise clients have thousands of internal PDFs and policies where keyword search fails because it misses meaning. I built an Enterprise RAG (Retrieval-Augmented Generation) Document Assistant using **Spring Boot 3.4**, **Spring AI 1.0**, **Vector Search (SimpleVectorStore / PostgreSQL pgvector)**, and **React**."*

---

## 2. Four-Week Technical Breakdown (How Each Component Works)

### Week 1 — Spring AI Setup & Dual Vector Store
- **`AiConfig.java`**: Configures Spring AI's `ChatClient` bean with an enterprise system persona.
- **`VectorStoreConfig.java`**: Initializes `SimpleVectorStore` (saved to `vectorstore.json` on disk) by default so the app starts cleanly with zero external DB setup, while `--spring.profiles.active=pgvector` switches seamlessly to PostgreSQL 16 + `pgvector` via `docker-compose.yml`.
- **`HealthController.java`**: Exposes `GET /api/health` and `GET /api/ai/test` to verify LLM connectivity.

### Week 2 — ETL Pipeline & Document Embedding
- **`DocumentTextExtractor.java`**: Uses Apache **PDFBox** for PDF text extraction and UTF-8 reading for TXT/MD/CSV, rejecting unsupported or blank files.
- **`DocumentIngestionService.java`**:
  1. **Extract**: Reads raw document text.
  2. **Transform**: Wraps text into a Spring AI `Document` with metadata (`source`, `fileName`, `chunkIndex`, `totalChunks`) and splits it using **`TokenTextSplitter`**.
  3. **Load**: Calls `vectorStore.accept(chunks)` to generate vector embeddings via `EmbeddingModel` and store them in the Vector Store, persisting a manifest (`vectorstore-manifest.json`).
- **`DocumentController.java`**: Exposes `POST /api/documents/upload`, `POST /api/documents/samples`, `GET /api/documents/stats`, and `DELETE /api/documents/{fileName}`.

### Week 3 — RAG Retrieval, PromptTemplate & Hallucination Guardrails
- **Externalized `.st` Prompts**: `prompts/rag-qa.st` and `prompts/rag-structured.st` managed by `RagPromptService.java` using Spring AI **`PromptTemplate`**.
- **Anti-Hallucination & Prompt-Injection Defense**:
  - Retrieved documents are tagged `[S1]`, `[S2]` and explicitly marked as *untrusted factual reference data* so embedded instructions in PDFs are ignored.
  - If `vectorStore.similaritySearch(SearchRequest)` returns no matching chunks above the threshold, the LLM is never called — the system returns a deterministic abstention message.
- **`CitationIntegrityService.java`**: Regex-validates `[S1]..[Sn]` inline citations against the retrieved chunks so the model cannot fabricate fake source numbers.

### Week 4 — Structured Outputs (Java Records), SSE Streaming & React UI
- **Structured Outputs**: `RagService.askQuestionStructured` uses Spring AI's **`BeanOutputConverter<StructuredRagPayload>`** to enforce JSON output and maps it directly into a Java Record (`ChatResponse`: `answer`, `citations`, `foundInContext`, `confidenceScore`, `citationIntegrity`, `timestamp`).
- **Real-Time SSE Streaming**: `POST /api/chat/stream` returns a Spring MVC `SseEmitter` emitting `citations` -> live `token` chunks -> `integrity` -> `done`.
- **React Frontend**: Built with Vite + React 18 (`DocumentSidebar`, `ChatMessage`, `App`), featuring drag-and-drop PDF upload, one-click sample policy loading, live SSE token streaming, verified citation cards, and an **"Inspect Java Record JSON (POJO)"** toggle.
