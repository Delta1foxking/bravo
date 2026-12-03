import { RAG } from 'react-native-rag';
import { OPSQLiteVectorStore } from '@react-native-rag/op-sqlite';
import { ExecuTorchEmbeddings } from '@react-native-rag/executorch';
import { ALL_MINILM_L6_V2 } from 'react-native-executorch';

let ragInstance: RAG | null = null;

export async function initRag(): Promise<RAG> {
  if (ragInstance) return ragInstance;

  const vectorStore = new OPSQLiteVectorStore({
    name: 'pocketpal_knowledge',
    embeddings: new ExecuTorchEmbeddings(ALL_MINILM_L6_V2),
  });

  ragInstance = new RAG({ vectorStore } as any);
  await ragInstance.load();
  return ragInstance;
}

// Add uploaded document to knowledge base
export async function addDocumentToBrain(text: string, filename: string): Promise<void> {
  const rag = await initRag();
  // splitAddDocument automatically chunks + vectorizes
  await rag.splitAddDocument(text, undefined, undefined);
}

// Retrieve relevant context (does not generate answer, only returns fragments)
export async function retrieveContext(query: string, k: number = 3): Promise<string> {
  const rag = await initRag();
  // Access vectorStore's similarity search through the RAG instance
  const store = (rag as any).vectorStore;
  if (!store || typeof store.similaritySearch !== 'function') {
    return '';
  }
  const results = await store.similaritySearch(query, k);
  if (!results || results.length === 0) return '';
  return results.map((r: any) => r.document || r.text || '').join('\n\n---\n\n');
}