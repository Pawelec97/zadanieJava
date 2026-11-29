import { useEffect, useState } from 'react'

// Kontrakt: specs/001-data-model-and-generator/contracts/readiness.md
// Backend nie odpowiada, dopóki generator ładuje dane (nginx zwraca 502/503/504) — wtedy
// pokazujemy komunikat i ponawiamy. Zastąpione listą produktów w specu 002.
const RETRY_MS = 3000

type Status = 'loading' | 'ready'

function App() {
  const [status, setStatus] = useState<Status>('loading')

  useEffect(() => {
    let timer: ReturnType<typeof setTimeout> | undefined
    let cancelled = false

    const check = async () => {
      try {
        const res = await fetch('/api/actuator/health')
        const body: { status?: string } = res.ok ? await res.json() : {}
        if (body.status === 'UP') {
          if (!cancelled) setStatus('ready')
          return
        }
      } catch {
        // błąd sieci = backend jeszcze nie wstał
      }
      if (!cancelled) timer = setTimeout(check, RETRY_MS)
    }

    check()
    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [])

  return (
    <main>
      <h1>Katalog produktów</h1>
      {status === 'loading' ? <p>Trwa ładowanie danych…</p> : <p>Dane gotowe.</p>}
    </main>
  )
}

export default App
