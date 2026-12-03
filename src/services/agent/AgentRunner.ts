import { retrieveContext } from '../rag/RagService';

// Before original code sends userMessage to model
let context = '';
try {
  context = await retrieveContext(userMessage, 3);
} catch (e) {
  // Knowledge base is empty or not initialized, ignore
}

const finalPrompt = context
  ? `[Knowledge Base Context]:\n${context}\n\n[User Question]: ${userMessage}`
  : userMessage;

// Then use finalPrompt instead of userMessage to call the model