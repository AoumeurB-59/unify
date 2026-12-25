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
import { setActiveDesignSystem } from './design-system/active';
import { loadDesignSystemConfig } from './design-system/loader';
import './styles.css';

async function bootstrap(): Promise<void> {
  const result = await loadDesignSystemConfig();
  setActiveDesignSystem(result.config);
  if (result.status === 'invalid' && import.meta.env.DEV) {
    console.error('Surcharge du design system refusée, défauts appliqués :', result.issues);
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
