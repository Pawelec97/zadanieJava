import '@mantine/core/styles.css'

import { MantineProvider } from '@mantine/core'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Route, Routes } from 'react-router'
import { isBackendStarting } from './api'
import ProductListPage from './ProductListPage'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Backend w trakcie ładowania danych → ponawiaj bez końca co 3 s; inne błędy — raz.
      retry: (failureCount, error) => isBackendStarting(error) || failureCount < 1,
      retryDelay: 3000,
      refetchOnWindowFocus: false,
    },
  },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <MantineProvider>
      <QueryClientProvider client={queryClient}>
        <BrowserRouter>
          <Routes>
            <Route path="/" element={<ProductListPage />} />
          </Routes>
        </BrowserRouter>
      </QueryClientProvider>
    </MantineProvider>
  </StrictMode>,
)
