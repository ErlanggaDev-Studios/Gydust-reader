import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import { installReaderFonts } from './fonts';
import './styles.css';
import './font-picker.css';

installReaderFonts();

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
