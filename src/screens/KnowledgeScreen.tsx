import React, { useState } from 'react';
import { View, Button, Text, ScrollView, Alert } from 'react-native';
import { Files } from 'nitro-picker';
import { addDocumentToBrain } from '../services/rag/RagService';

export default function KnowledgeScreen() {
  const [logs, setLogs] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);

  const pickAndIngest = async () => {
    try {
      setLoading(true);
      const files = await Files.pickFiles({ mimeTypes: ['text/plain'] });
      if (files.length === 0) return;

      const file = files[0];
      const response = await fetch(file.uri);
      const text = await response.text();

      if (!text || text.length < 10) {
        Alert.alert('File too short', 'Please upload a text file with content.');
        return;
      }

      await addDocumentToBrain(text, file.name);
      setLogs(prev => [`✅ Ingested: ${file.name} (${text.length} chars)`, ...prev]);
    } catch (e: any) {
      Alert.alert('Failed', e.message || 'Unknown error');
    } finally {
      setLoading(false);
    }
  };

  return (
    <View style={{ flex: 1, padding: 20, backgroundColor: '#fff' }}>
      <Text style={{ fontSize: 18, fontWeight: 'bold', marginBottom: 16 }}>
        Knowledge Base
      </Text>
      <Button
        title={loading ? 'Processing...' : 'Upload .txt Document'}
        onPress={pickAndIngest}
        disabled={loading}
      />
      <ScrollView style={{ marginTop: 20 }}>
        {logs.map((l, i) => (
          <Text key={i} style={{ fontSize: 13, color: '#333', marginBottom: 6 }}>
            {l}
          </Text>
        ))}
      </ScrollView>
    </View>
  );
}