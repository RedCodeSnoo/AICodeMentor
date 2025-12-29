import * as React from 'react';
import { createRoot } from 'react-dom/client';
import App from './App'
import 'bulma/css/bulma.css'
import { HashRouter } from "react-router-dom";
import { UserProvider } from './context/UserContext';

createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <UserProvider>
      <HashRouter>
        <App />
      </HashRouter>
    </UserProvider>
  </React.StrictMode>,
)