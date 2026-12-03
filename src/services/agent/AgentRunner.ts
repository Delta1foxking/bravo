import { retrieveContext } from '../rag/RagService';

let context = '';
try {
  context = await retrieveContext(userMessage, 3);
} catch {}

const finalPrompt = context
  ? `[Knowledge Base Context]:\n${context}\n\n[User Question]: ${userMessage}`
  : userMessage;