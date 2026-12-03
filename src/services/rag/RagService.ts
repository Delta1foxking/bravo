import { RAG } from 'react-native-rag';
import { OPSQLiteVectorStore } from '@react-native-rag/op-sqlite';
import { ExecuTorchEmbeddings } from '@react-native-rag/executorch';
import { ALL_MINILM_L6_V2 } from 'react-native-executorch';

let ragInstance: RAG | null = null;
let vectorStore: OPSQLiteVectorStore | null = null;

export async function initRag(): Promise<RAG> {
  if (ragInstance) return ragInstance;

  vectorStore = new OPSQLiteVectorStore({
    name: 'pocketpal_knowledge',
    embeddings: new ExecuTorchEmbeddings(ALL_MINILM_L6_V2),
  });
  await vectorStore.init();

  ragInstance = new RAG({ vectorStore } as any);
  await ragInstance.load();
  return ragInstance;
}

export async function addDocumentToBrain(text: string, filename: string): Promise<void> {
  const rag = await initRag();
  await rag.splitAddDocument(text, undefined, undefined);
}

export async function retrieveContext(query: string, k: number = 3): Promise<string> {
  if (!vectorStore) await initRag();
  if (!vectorStore) return '';
  try {
    const results = await vectorStore.similaritySearch(query, k);
    if (!results || results.length === 0) return '';
    return results.map((r: any) => r.content || '').filter(Boolean).join('\n\n---\n\n');
  } catch {
    return '';
  }
}