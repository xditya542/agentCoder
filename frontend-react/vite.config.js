import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Vite dev server runs on http://localhost:5173 by default.
// The Spring Boot backend already allows this origin in its CORS config.
export default defineConfig({
  plugins: [react()],
  server: { port: 5173 },
});
