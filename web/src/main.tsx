import '@fontsource-variable/geist/index.css';
import '@fontsource-variable/geist-mono/index.css';
import '@fontsource-variable/inter/index.css';
import '@fontsource-variable/cairo/index.css';
import '@fontsource/ibm-plex-sans-arabic/arabic-400.css';
import '@fontsource/ibm-plex-sans-arabic/arabic-500.css';
import '@fontsource/ibm-plex-sans-arabic/arabic-600.css';
import '@fontsource/ibm-plex-sans-arabic/arabic-700.css';
import '@fontsource/noto-sans-arabic/arabic-400.css';
import '@fontsource/noto-sans-arabic/arabic-500.css';
import '@fontsource/noto-sans-arabic/arabic-600.css';
import '@fontsource/noto-sans-arabic/arabic-700.css';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { bootstrapDesignSystem } from './design-system/bootstrap';
import './styles.css';

async function bootstrap(): Promise<void> {
  const { override, catalog } = await bootstrapDesignSystem();
  if (import.meta.env.DEV) {
    if (override.status === 'invalid') {
      console.error('Surcharge du design system refusée, défauts appliqués :', override.issues);
    }
    if (catalog.issues.length > 0) {
      console.error('Catalogue du design system ignoré ou partiel :', catalog.issues);
    }
  }

  const container = document.getElementById('root');
  if (container === null) {
    throw new Error('Root element #root not found');
  }

  createRoot(container).render(
    <StrictMode>
      <App />
    </StrictMode>,
  );
}

void bootstrap();
