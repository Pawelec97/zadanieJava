import '@mantine/core/styles.css'

import { MantineProvider } from '@mantine/core'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { ApiError, isBackendStarting } from './api'
import BulkJobPage from './bulk/BulkJobPage'
import ProductFormPage from './form/ProductFormPage'
import ProductListPage from './list/ProductListPage'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Backend w trakcie ładowania danych → ponawiaj bez końca co 3 s; błędy klienta (4xx) — nie ponawiaj;
      // pozostałe — raz.
      retry: (failureCount, error) =>
        isBackendStarting(error) || (failureCount < 1 && !(error instanceof ApiError && error.status < 500)),
      retryDelay: 3000,
      refetchOnWindowFocus: false,
    },
  },
})

// Router danych (createBrowserRouter) — potrzebny do useBlocker (ostrzeżenie o niezapisanych zmianach, 003).
const router = createBrowserRouter([
  { path: '/', element: <ProductListPage /> },
  { path: '/products/new', element: <ProductFormPage key="new" /> },
  { path: '/products/:id', element: <ProductFormPage key="edit" /> },
  { path: '/bulk-jobs/:id', element: <BulkJobPage /> },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <MantineProvider>
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>
    </MantineProvider>
  </StrictMode>,
)
