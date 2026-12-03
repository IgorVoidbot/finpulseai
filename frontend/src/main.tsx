import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
// Fontes empacotadas no bundle (sem Google Fonts: nenhuma requisição a terceiros, funciona offline).
import '@fontsource-variable/plus-jakarta-sans';
import '@fontsource-variable/jetbrains-mono';
import { App } from './App';
import './index.css';

const root = document.getElementById('root');
if (!root) throw new Error('#root não encontrado');

createRoot(root).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
