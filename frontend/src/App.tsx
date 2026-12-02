import { useEffect, useState } from 'react'

/** Temporary: proves the dev proxy reaches the backend. Replaced by routing in File 7. */
export default function App() {
  const [backend, setBackend] = useState('checking…')

  useEffect(() => {
    fetch('/actuator/health')
      .then((response) => response.json())
      .then((body: { status?: string }) => setBackend(body.status ?? 'unknown'))
      .catch(() => setBackend('unreachable'))
  }, [])

  return (
    <main>
      <h1>PharmaPlus</h1>
      <p>Backend: {backend}</p>
    </main>
  )
}