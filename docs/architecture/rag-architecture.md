# RAG system architecture

Eight components, in two flows. Ingestion turns documents into searchable chunks. The query flow
answers a question from those chunks.

```mermaid
flowchart LR
  SRC[/Source documents/]
  USER([User])

  subgraph Ingestion
    DL[DocumentLoader]
    TIKA[[Apache Tika]]
    CH[Chunking<br/>512 / 50]
    EM[Embedding<br/>Voyage document]
    Q[(Quarantine<br/>not retrievable)]
    VS[(VectorStore<br/>PostgreSQL + pgvector<br/>document_chunks)]
    DL -- binary file --> TIKA
    TIKA -- extracted text --> DL
    DL -- text and metadata --> CH
    SD[(source_documents<br/>name and pages)]
    DL -- name and pages --> SD
    CH -- accepted chunks --> EM
    CH -- flagged chunks --> Q
    EM -- chunks and vectors --> VS
  end

  subgraph Query
    QE[QueryEmbedding<br/>Voyage query]
    RT[Retrieval]
    CB[ContextBuilder]
    GN[Generation<br/>Gemini 2.5 Flash via Spring AI]
    QE -- query vector --> RT
    RT -- retrieved chunks --> CB
    CB -- context --> GN
    AU[(retrieval_audit_records)]
    GN -. hashes and IDs .-> AU
  end

  VOY[[Voyage AI API]]
  GEM[[Gemini API]]

  SRC -- files --> DL
  USER -- "POST /api/query with API key" --> QE
  SD -- name and page --> RT
  RT -- query vector and filters --> VS
  VS -- matching chunks --> RT
  GN -- answer --> USER
  EM -. chunk text / vectors, Spring AI EmbeddingModel .- VOY
  QE -. question text / query vector, Spring AI EmbeddingModel .- VOY
  GN -. prompt / completion, Spring AI ChatModel .- GEM
```

## Ingestion flow

1. DocumentLoader takes a file from an allowlisted source and extracts its text with Tika.
2. Chunking scans the text, splits it into chunks of 512 tokens with 50 overlap, and scans again.
3. Flagged documents and chunks go to quarantine, outside the retrievable store.
4. Embedding sends the accepted chunks to Voyage AI with input type `document`.
5. VectorStore saves each chunk, its metadata and its vector in `document_chunks`.

## Query flow
1. The caller sends `POST /api/query` with an API key, which gives their tenant, clearance and roles.
2. QueryEmbedding screens the question and redacts personal data and secrets.
3. Retrieval reads the VectorStore with the tenant, sensitivity and role filters inside the search
   call. Before that it applies the rate limit and embeds the question with input type `query`; after
   it, it re-checks each chunk against `source_documents` (display name and pages) and the
   quarantine.
4. ContextBuilder rescans the retrieved chunks and builds a numbered context within its token budget.
5. Generation sends the question and context to Gemini 2.5 Flash through Spring AI and checks the
   answer and its citations.
6. With no usable chunk or no valid citation, the answer is the fixed fallback sentence.
7. An audit record with keyed hashes and chunk IDs is written, and the answer goes back with its
   sources.

## Components

| Component | Role | Spec |
|---|---|---|
| DocumentLoader | Loads and extracts documents from allowlisted sources | [01](../components/01-document-loader.md) |
| Chunking | Splits and screens text | [02](../components/02-chunking.md) |
| Embedding | Turns chunks into vectors | [03](../components/03-embedding.md) |
| VectorStore | Stores and searches chunks | [04](../components/04-vector-store.md) |
| QueryEmbedding | Screens and embeds the question | [05](../components/05-query-embedding.md) |
| Retrieval | Finds the chunks a user may see | [06](../components/06-retrieval.md) |
| ContextBuilder | Assembles the model's context | [07](../components/07-context-builder.md) |
| Generation | Writes the answer | [08](../components/08-generation.md) |

## External systems

- **Voyage AI**: embeddings (`voyage-3.5`, 1024 dimensions).
- **Gemini API**: generation, reached only through Spring AI.
- **PostgreSQL + pgvector**: the chunk store.
- **Apache Tika**: text extraction, in process through Spring AI's document reader.
