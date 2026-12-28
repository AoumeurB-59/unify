import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { fileURLToPath } from 'node:url';
import { loadEnv } from 'vite';
import { defineConfig } from 'vitest/config';

export default defineConfig(({ command, mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const showcaseEnabled =
    command === 'serve' || mode === 'demo' || env.VITE_DESIGN_SYSTEM_SHOWCASE === 'true';
  const showcaseModule = showcaseEnabled
    ? './src/showcase/DesignSystemShowcase.tsx'
    : './src/showcase/ShowcaseDisabled.tsx';

  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
        '@showcase': fileURLToPath(new URL(showcaseModule, import.meta.url)),
      },
    },
    server: {
      port: 5173,
    },
    preview: {
      port: 4173,
    },
    test: {
      testTimeout: 15_000,
      maxWorkers: 2,
    },
  };
});
