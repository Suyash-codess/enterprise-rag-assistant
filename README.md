# Enterprise RAG Document Assistant (Axlero Solutions)

An enterprise Retrieval-Augmented Generation (RAG) document assistant built with **Spring Boot**, **Spring AI**, **pgvector / SimpleVectorStore**, and **React**.  
Designed and implemented as an individual solo-execution project per **Axlero SOP v1.1 (Sections 5, 6, 7 & 9 — Solo Fallback)**.

## Core Capabilities
- **Week 1 — AI & Vector Store Foundation**: Spring AI `ChatClient` + dual VectorStore (`SimpleVectorStore` file-backed default + PostgreSQL `pgvector` Docker profile).
- **Week 2 — ETL Document Pipeline**: PDF (`Apache PDFBox`) and plain-text/Markdown ingestion, `TokenTextSplitter` chunking, metadata tagging, and vector embedding persistence.
- **Week 3 — Grounded RAG Engine**: Vector similarity search, `[S1]`/`[S2]` source-tagged `PromptTemplate` `.st` templates, anti-hallucination guardrails, and citation integrity validation.
- **Week 4 — Structured Outputs & ChatGPT-Style UI**: Spring AI `BeanOutputConverter` mapping LLM output directly into Java Records, real-time SSE token streaming, Swagger/OpenAPI docs, and an interactive React workspace.

## Quick Start
1. **Backend**: `cd backend && ./mvnw.cmd spring-boot:run` (`http://localhost:8081`, Swagger UI at `/swagger-ui.html`)
2. **Frontend**: `cd frontend && npm install && npm run dev` (`http://localhost:5173`)
