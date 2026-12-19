CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS hstore;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Spring AI PgVectorStore (initialize-schema: true) provisions vector_store
-- using the embedding model's configured dimensions (e.g., 768 for Gemini/Ollama or 1536 for OpenAI).
