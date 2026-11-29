import { useEffect, useState } from 'react'

// Szkielet: sprawdza, czy front → nginx/Vite proxy → backend → baza działa.
// Zastąpione listą produktów w plastrze 002.
function App() {
  const [status, setStatus] = useState('sprawdzam…')

  useEffect(() => {
    fetch('/api/actuator/health')
      .then((res) => res.json())
      .then((body: { status: string }) => setStatus(body.status))
      .catch(() => setStatus('brak połączenia z backendem'))
  }, [])

  return (
    <main>
      <h1>Katalog produktów</h1>
      <p>Backend: {status}</p>
    </main>
  )
}

export default App
